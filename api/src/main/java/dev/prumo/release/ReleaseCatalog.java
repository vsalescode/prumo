package dev.prumo.release;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import dev.prumo.integration.EndOfLifeClient;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ReleaseCycle;
import dev.prumo.release.CurrentReleases.ProductReleases;

/**
 * Guarda pronto, na memória, o painel "Qual versão eu instalo?", no mesmo esquema das abas de alertas
 * (ADR 0009): só {@link #refresh()} consulta o endoflife.date, e a requisição lê a cópia guardada.
 *
 * <p>Cada produto tem a hora da própria consulta. Se a consulta de um produto falha, ele fica com a versão
 * anterior e, depois de duas horas sem resposta, aparece no aviso de atraso. Se o endoflife.date responde
 * que o produto não existe ou não tem mais ciclo com suporte, a versão anterior sai do painel: ela deixou de
 * valer. A atualização monta a cópia inteira e só então a troca, então uma leitura nunca mistura duas rodadas.
 *
 * <p>Uma rodada com falha pede a próxima mais cedo ({@link #refreshDue()}): sem isso, um endoflife.date fora do ar
 * no deploy deixaria a aba sem nada por uma hora inteira. A espera dobra a cada rodada com falha seguida, para uma
 * falha que não passa (um produto com resposta quebrada, por exemplo) não repetir as 15 consultas a cada 5 minutos.
 */
@Service
@EnableConfigurationProperties(ReleaseProperties.class)
public class ReleaseCatalog {

    private static final Logger log = LoggerFactory.getLogger(ReleaseCatalog.class);

    private static final Duration CLOCK_SLACK = Duration.ofSeconds(30);

    private final EndOfLifeClient endOfLife;
    private final ReleaseProperties properties;
    private final Clock clock;

    private volatile Snapshot snapshot = Snapshot.NOT_LOADED;

    public ReleaseCatalog(EndOfLifeClient endOfLife, ReleaseProperties properties, Clock clock) {
        this.endOfLife = endOfLife;
        this.properties = properties;
        this.clock = clock;
    }

    public CurrentReleases current() {
        Snapshot current = snapshot;
        if (current.entries().isEmpty()) {
            throw new ReleasesUnavailableException(unavailableMessage(current));
        }
        Instant now = clock.instant();
        Duration maxAge = properties.refreshInterval().multipliedBy(2);
        List<ProductReleases> list = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        List<String> withoutSupport = new ArrayList<>();
        Map<String, Long> staleHours = new LinkedHashMap<>();
        Instant oldest = now;
        for (TrackedProduct product : TrackedProduct.values()) {
            Entry entry = current.entries().get(product);
            if (entry == null) {
                Gap gap = current.gaps().get(product);
                (gap == Gap.FAILED ? failed : withoutSupport).add(product.displayName());
                continue;
            }
            list.add(entry.releases());
            if (entry.fetchedAt().isBefore(oldest)) {
                oldest = entry.fetchedAt();
            }
            Duration age = Duration.between(entry.fetchedAt(), now);
            if (age.compareTo(maxAge) > 0) {
                staleHours.put(product.displayName(), age.toHours());
            }
        }
        List<String> warnings = new ArrayList<>();
        if (!failed.isEmpty()) {
            warnings.add("Não deu para carregar " + names(failed) + " agora.");
        }
        if (!withoutSupport.isEmpty()) {
            warnings.add("O " + ExternalService.END_OF_LIFE.displayName() + " não trouxe versão com suporte de "
                    + names(withoutSupport) + " agora.");
        }
        if (!staleHours.isEmpty()) {
            warnings.add(staleWarning(staleHours, list.size()));
        }
        return new CurrentReleases(oldest, warnings.isEmpty(), List.copyOf(warnings), List.copyOf(list));
    }

    /**
     * Se já é hora de outra rodada: na primeira vez, quando passou o {@code refresh-interval} ou, se algum produto
     * falhou, quando passou a espera de {@link #retryWait(int)}. Um produto que o endoflife.date não tem não conta
     * como falha: perguntar de novo em 5 minutos não traria outra resposta.
     *
     * <p>A folga de {@link #CLOCK_SLACK} cobre o relógio da tarefa, que não é o mesmo do {@link Clock}: sem ela, um
     * ajuste de segundos no relógio do sistema faria a rodada da hora cair no acordar seguinte.
     */
    public boolean refreshDue() {
        Snapshot current = snapshot;
        if (!current.refreshed()) {
            return true;
        }
        Duration wait = current.failedRounds() > 0 ? retryWait(current.failedRounds()) : properties.refreshInterval();
        return !clock.instant().plus(CLOCK_SLACK).isBefore(current.refreshedAt().plus(wait));
    }

    /** {@code retry-interval} na primeira falha, o dobro a cada falha seguida, no máximo o {@code refresh-interval}. */
    Duration retryWait(int failedRounds) {
        Duration wait = properties.retryInterval();
        for (int i = 1; i < failedRounds && wait.compareTo(properties.refreshInterval()) < 0; i++) {
            wait = wait.multipliedBy(2);
        }
        return wait.compareTo(properties.refreshInterval()) < 0 ? wait : properties.refreshInterval();
    }

    /** Consulta os ciclos de cada produto, monta a cópia nova e troca a anterior de uma vez. */
    public void refresh() {
        Snapshot previous = snapshot;
        LocalDate today = LocalDate.now(clock);
        Map<TrackedProduct, Entry> entries = new EnumMap<>(TrackedProduct.class);
        Map<TrackedProduct, Gap> gaps = new EnumMap<>(TrackedProduct.class);
        boolean failures = false;
        for (TrackedProduct product : TrackedProduct.values()) {
            Optional<List<ReleaseCycle>> cycles;
            try {
                cycles = endOfLife.releaseCycles(product.endOfLifeId());
            } catch (RuntimeException e) {
                log.warn("Atualização das versões de {} falhou: {}", product.endOfLifeId(), e.toString());
                failures = true;
                Entry kept = previous.entries().get(product);
                if (kept != null) {
                    entries.put(product, kept);
                } else {
                    gaps.put(product, Gap.FAILED);
                }
                continue;
            }
            Optional<ProductReleases> advice = cycles.flatMap(found -> ReleaseAdvice.advise(product, found, today));
            if (advice.isPresent()) {
                entries.put(product, new Entry(advice.get(), clock.instant()));
            } else {
                log.warn("Sem ciclo com suporte para {} no endoflife.date", product.endOfLifeId());
                gaps.put(product, Gap.NO_SUPPORTED_CYCLE);
            }
        }
        int failedRounds = failures ? previous.failedRounds() + 1 : 0;
        snapshot = new Snapshot(true, clock.instant(), failedRounds, Collections.unmodifiableMap(entries),
                Collections.unmodifiableMap(gaps));
    }

    /** Cada produto atrasado com a própria idade: uma idade só para todos diria que alguns são mais velhos do que são. */
    private static String staleWarning(Map<String, Long> staleHours, int listed) {
        String reason = "o " + ExternalService.END_OF_LIFE.displayName() + " não respondeu às últimas atualizações";
        Set<Long> ages = new HashSet<>(staleHours.values());
        if (ages.size() == 1) {
            long hours = ages.iterator().next();
            String which = staleHours.size() == listed
                    ? "Estas versões são"
                    : "As versões de " + names(List.copyOf(staleHours.keySet())) + " são";
            return which + " de " + hours + " horas atrás: " + reason + ".";
        }
        List<String> each = new ArrayList<>();
        staleHours.forEach((name, hours) -> each.add(name + " (" + hours + " horas)"));
        return "Versões atrasadas, porque " + reason + ": " + names(each) + ".";
    }

    private static String unavailableMessage(Snapshot current) {
        if (!current.refreshed()) {
            return "As versões ainda estão sendo carregadas. Tente de novo em alguns segundos.";
        }
        if (current.gaps().containsValue(Gap.FAILED)) {
            return "O " + ExternalService.END_OF_LIFE.displayName() + " não respondeu. Tente de novo em alguns minutos.";
        }
        return "O " + ExternalService.END_OF_LIFE.displayName()
                + " não trouxe nenhuma versão com suporte agora. Tente de novo mais tarde.";
    }

    private static String names(List<String> names) {
        return String.join(", ", names);
    }

    /** Por que um produto não está no painel. */
    private enum Gap {
        /** A consulta falhou e não havia versão anterior para manter. */
        FAILED,
        /** O endoflife.date respondeu, mas não conhece o produto ou não há ciclo com suporte. */
        NO_SUPPORTED_CYCLE
    }

    private record Entry(ProductReleases releases, Instant fetchedAt) {
    }

    /**
     * Uma rodada de atualização inteira; a requisição lê sempre uma só.
     *
     * @param failedRounds quantas rodadas seguidas, até esta, tiveram a consulta de algum produto falhando, mesmo que
     *                     ele tenha ficado com a versão anterior; zero numa rodada limpa
     */
    private record Snapshot(boolean refreshed, Instant refreshedAt, int failedRounds,
            Map<TrackedProduct, Entry> entries, Map<TrackedProduct, Gap> gaps) {

        static final Snapshot NOT_LOADED = new Snapshot(false, Instant.EPOCH, 0, Map.of(), Map.of());
    }
}
