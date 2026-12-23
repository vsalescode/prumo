package dev.prumo.check;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.springframework.stereotype.Component;

import dev.prumo.check.RiskSignal.Kind;
import dev.prumo.integration.MalwareReport;

/**
 * Tira os {@link RiskSignal sinais de risco} de um pacote que existe ou existiu no registro.
 *
 * <p>Os limites vêm de uma medição de dezembro de 2026: nenhum de 470 pacotes legítimos (as dependências do front do
 * Prumo e a cauda das listas de populares) tinha menos de 30 dias, contra 97% dos malwares recentes do npm; menos de
 * 1.000 downloads por semana pegou 80% dos malwares e 7% da cauda do npm, quase sempre pacotes antigos de nicho.
 */
@Component
public class RiskAssessor {

    static final int NEW_DAYS = 30;
    static final long FEW_WEEKLY_DOWNLOADS = 1_000;
    /** Escopo inventado na frente de um destes ({@code @evil/lodash}) conta como nome parecido. */
    static final int SCOPE_SQUAT_TOP = 1_000;

    private final PopularPackages popular;
    private final LookalikeDetector lookalikes;
    private final Clock clock;

    public RiskAssessor(PopularPackages popular, LookalikeDetector lookalikes, Clock clock) {
        this.popular = popular;
        this.lookalikes = lookalikes;
        this.clock = clock;
    }

    /**
     * @param name    nome já validado
     * @param malware registros de malware do OSV para esse nome, de qualquer versão
     */
    public List<RiskSignal> assess(CheckEcosystem ecosystem, String name, RegistryFacts facts,
                                   List<MalwareReport> malware) {
        List<RiskSignal> signals = new ArrayList<>();
        if (facts.securityHolder()) {
            signals.add(new RiskSignal(Kind.REMOVED_BY_NPM, null));
        }
        addUsage(ecosystem, name, facts, signals);
        // Pacote novo, pouco usado ou tirado do ar: ainda não tem uso que mostre que é o que diz ser.
        boolean unproven = !signals.isEmpty() || facts.unpublished();

        addMalware(facts, malware, unproven, signals);
        if (unproven) {
            lookalike(ecosystem, name).ifPresent(l -> signals.add(new RiskSignal(Kind.LOOKALIKE, l.popular())));
        }
        if (!facts.installScripts().isEmpty()) {
            signals.add(new RiskSignal(Kind.INSTALL_SCRIPTS, String.join(", ", facts.installScripts())));
        }
        if (facts.repository() == null) {
            signals.add(new RiskSignal(Kind.NO_REPOSITORY, null));
        }
        if (facts.deprecation() != null) {
            signals.add(new RiskSignal(Kind.DEPRECATED, facts.deprecation()));
        }
        return List.copyOf(signals);
    }

    private void addUsage(CheckEcosystem ecosystem, String name, RegistryFacts facts, List<RiskSignal> signals) {
        if (facts.firstPublished() == null) {
            // Sem data não dá para provar que o pacote é antigo.
            signals.add(new RiskSignal(Kind.NEW, null));
        } else {
            long days = Math.max(0, Duration.between(facts.firstPublished(), clock.instant()).toDays());
            if (days < NEW_DAYS) {
                signals.add(new RiskSignal(Kind.NEW, String.valueOf(days)));
            }
        }
        switch (ecosystem) {
            case NPM -> {
                // Sem contagem é pacote recém-publicado ou spam que o npm deixou de contar: nos dois casos, pouco uso.
                // Já a API fora do ar não diz nada sobre o uso.
                Long downloads = facts.weeklyDownloads();
                if (!facts.downloadsUnavailable() && (downloads == null || downloads < FEW_WEEKLY_DOWNLOADS)) {
                    signals.add(new RiskSignal(Kind.FEW_DOWNLOADS, downloads == null ? null : downloads.toString()));
                }
            }
            case PYPI -> {
                if (popular.rank(ecosystem, name).isEmpty()) {
                    signals.add(new RiskSignal(Kind.LITTLE_USED, null));
                }
            }
        }
    }

    /**
     * Malware em versões específicas só fica restrito a elas num pacote com uso comprovado, quando a versão de hoje está
     * limpa e nenhuma faixa do registro ficou sem fim, como o {@code pymilvus} 3.0.6. Num pacote novo, como o {@code termtint}, a lista costuma ser todas as
     * versões que ele tem.
     */
    private static void addMalware(RegistryFacts facts, List<MalwareReport> malware, boolean unproven,
                                   List<RiskSignal> signals) {
        Set<String> malwareIds = new LinkedHashSet<>();
        Set<String> compromised = new LinkedHashSet<>();
        for (MalwareReport report : malware) {
            boolean wholePackage = report.openEnded() || unproven || facts.latestVersion() == null
                    || report.versions().contains(facts.latestVersion());
            if (wholePackage) {
                malwareIds.add(report.id());
            } else {
                // Registro só com faixas fechadas não enumera as versões: o ID é o que dá para mostrar.
                compromised.addAll(report.versions().isEmpty() ? List.of(report.id()) : report.versions());
            }
        }
        if (!malwareIds.isEmpty()) {
            signals.add(new RiskSignal(Kind.MALWARE, String.join(", ", malwareIds)));
        } else if (!compromised.isEmpty()) {
            signals.add(new RiskSignal(Kind.COMPROMISED_VERSIONS, String.join(", ", compromised)));
        }
    }

    private Optional<Lookalike> lookalike(CheckEcosystem ecosystem, String name) {
        Optional<Lookalike> found = lookalikes.find(ecosystem, name);
        if (found.isPresent() || ecosystem != CheckEcosystem.NPM || !name.startsWith("@") || !name.contains("/")) {
            return found;
        }
        // A distância não pega escopo inventado sobre nome popular sem escopo: @evil/lodash fica longe de lodash.
        String bare = name.substring(name.indexOf('/') + 1);
        OptionalInt rank = popular.rank(ecosystem, bare);
        return rank.isPresent() && rank.getAsInt() <= SCOPE_SQUAT_TOP
                ? Optional.of(new Lookalike(bare, rank.getAsInt()))
                : Optional.empty();
    }
}
