package dev.prumo.release;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import dev.prumo.integration.EndOfLifeClient;
import dev.prumo.integration.ExternalService;
import dev.prumo.release.CurrentReleases.ProductReleases;

/**
 * Guarda pronto, na memória, o painel "Qual versão eu instalo?", no mesmo esquema das abas de alertas
 * (ADR 0009): só {@link #refresh()} consulta o endoflife.date, e a requisição lê a cópia guardada.
 *
 * <p>Se um produto falha, ele fica com a versão anterior ou, se nunca carregou, fora do painel. Se a
 * atualização inteira falha, a cópia anterior continua no ar e sai marcada como atrasada depois de duas
 * atualizações perdidas.
 */
@Service
@EnableConfigurationProperties(ReleaseProperties.class)
public class ReleaseCatalog {

    private static final Logger log = LoggerFactory.getLogger(ReleaseCatalog.class);

    private final EndOfLifeClient endOfLife;
    private final ReleaseProperties properties;
    private final Clock clock;

    private final Map<TrackedProduct, ProductReleases> products = new ConcurrentHashMap<>();
    private volatile Instant updatedAt;
    private volatile boolean lastRefreshFailed;

    public ReleaseCatalog(EndOfLifeClient endOfLife, ReleaseProperties properties, Clock clock) {
        this.endOfLife = endOfLife;
        this.properties = properties;
        this.clock = clock;
    }

    public CurrentReleases current() {
        Instant updated = updatedAt;
        if (updated == null) {
            throw new ReleasesUnavailableException(lastRefreshFailed
                    ? "O " + ExternalService.END_OF_LIFE.displayName() + " não respondeu. Tente de novo em alguns minutos."
                    : "As versões ainda estão sendo carregadas. Tente de novo em alguns segundos.");
        }
        List<ProductReleases> list = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (TrackedProduct product : TrackedProduct.values()) {
            ProductReleases releases = products.get(product);
            if (releases == null) {
                missing.add(product.displayName());
            } else {
                list.add(releases);
            }
        }
        List<String> warnings = new ArrayList<>();
        if (!missing.isEmpty()) {
            warnings.add("Não deu para carregar " + String.join(", ", missing) + " agora.");
        }
        Duration age = Duration.between(updated, clock.instant());
        if (age.compareTo(properties.refreshInterval().multipliedBy(2)) > 0) {
            warnings.add("Estas versões são de " + age.toHours() + " horas atrás: o "
                    + ExternalService.END_OF_LIFE.displayName() + " não respondeu às últimas atualizações.");
        }
        return new CurrentReleases(updated, warnings.isEmpty(), List.copyOf(warnings), List.copyOf(list));
    }

    /** Consulta os ciclos de cada produto. Uma falha não impede os outros. */
    public void refresh() {
        LocalDate today = LocalDate.now(clock);
        boolean anyLoaded = false;
        for (TrackedProduct product : TrackedProduct.values()) {
            try {
                Optional<ProductReleases> advice = endOfLife.cycles(product.endOfLifeId())
                        .flatMap(cycles -> ReleaseAdvice.advise(product, cycles, today));
                if (advice.isPresent()) {
                    products.put(product, advice.get());
                    anyLoaded = true;
                } else {
                    log.warn("Sem ciclo com suporte para {} no endoflife.date", product.endOfLifeId());
                }
            } catch (RuntimeException e) {
                log.warn("Atualização das versões de {} falhou: {}", product.endOfLifeId(), e.toString());
            }
        }
        if (anyLoaded) {
            updatedAt = clock.instant();
        }
        lastRefreshFailed = !anyLoaded;
    }
}
