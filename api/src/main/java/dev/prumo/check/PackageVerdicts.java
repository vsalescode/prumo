package dev.prumo.check;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import dev.prumo.check.RiskSignal.Kind;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.MalwareReport;

/**
 * Decide o {@link Verdict} de um pacote a partir do que o registro e o OSV responderam.
 *
 * <p>Falha nunca vira veredito: sem resposta de um serviço, o pacote sai {@link Verdict#UNCHECKED}, a não ser que o
 * outro já baste para decidir. O que basta: registro de malware com faixa sem fim, o marcador de segurança do npm
 * e registro sem o pacote (que não instala, com ou sem malware).
 */
@Component
public class PackageVerdicts {

    /** Sinais que fazem desconfiar. Os outros são observações e não tiram o pacote de "estabelecido". */
    private static final Set<Kind> SUSPICIOUS = EnumSet.of(Kind.NEW, Kind.FEW_DOWNLOADS, Kind.LITTLE_USED,
            Kind.COMPROMISED_VERSIONS, Kind.LOOKALIKE);

    private final RiskAssessor assessor;
    private final LookalikeDetector lookalikes;

    public PackageVerdicts(RiskAssessor assessor, LookalikeDetector lookalikes) {
        this.assessor = assessor;
        this.lookalikes = lookalikes;
    }

    /**
     * @param name     nome já validado
     * @param registry fatos do registro; {@code Optional.empty()} quando o registro não conhece o pacote
     * @param malware  registros de malware do OSV para o nome
     */
    PackageCheck decide(CheckEcosystem ecosystem, String name, Lookup<Optional<RegistryFacts>> registry,
                        Lookup<List<MalwareReport>> malware) {
        List<String> unavailable = new ArrayList<>();
        if (registry.failed()) {
            unavailable.add(registry.unavailable());
        }
        if (malware.failed()) {
            unavailable.add(malware.unavailable());
        }

        if (registry.failed()) {
            List<MalwareReport> reports = malware.failed() ? List.of() : malware.value();
            List<MalwareReport> current = reports.stream().filter(MalwareReport::openEnded).toList();
            if (!current.isEmpty()) {
                return new PackageCheck(name, Verdict.MALICIOUS, List.of(malwareSignal(current)), null, unavailable);
            }
            // Sem o registro não dá para saber se as versões citadas são todas as do pacote; o veredito fica em
            // aberto, mas quem colou o nome fica sabendo que existe registro de malware para ele.
            List<RiskSignal> signals = reports.isEmpty() ? List.of() : List.of(compromisedSignal(reports));
            return new PackageCheck(name, Verdict.UNCHECKED, signals, null, unavailable);
        }

        Optional<RegistryFacts> facts = registry.value();
        if (facts.isEmpty() || facts.get().unpublished()) {
            if (!malware.failed() && !malware.value().isEmpty()) {
                // O registro já apagou o pacote, mas o OSV guarda o malware: quem colou o nome deve saber disso.
                return new PackageCheck(name, Verdict.MALICIOUS, List.of(malwareSignal(malware.value())), null,
                        unavailable);
            }
            // Não instala, então "não existe" vale mesmo sem o OSV.
            String suggestion = lookalikes.find(ecosystem, name).map(Lookalike::popular).orElse(null);
            return new PackageCheck(name, Verdict.NOT_FOUND, List.of(), suggestion, unavailable);
        }

        List<MalwareReport> reports = malware.failed() ? List.of() : malware.value();
        if (facts.get().downloadsUnavailable()) {
            unavailable.add(ExternalService.NPM_DOWNLOADS.displayName());
        }
        List<RiskSignal> signals = assessor.assess(ecosystem, name, facts.get(), reports);
        Set<Kind> kinds = signals.stream().map(RiskSignal::kind).collect(Collectors.toCollection(
                () -> EnumSet.noneOf(Kind.class)));
        Verdict verdict;
        if (kinds.contains(Kind.MALWARE) || kinds.contains(Kind.REMOVED_BY_NPM)) {
            verdict = Verdict.MALICIOUS;
        } else if (malware.failed()) {
            // Sem o OSV não dá para dizer que não há malware, nem que o pacote é só suspeito.
            verdict = Verdict.UNCHECKED;
        } else if (kinds.stream().anyMatch(SUSPICIOUS::contains)) {
            verdict = Verdict.SUSPICIOUS;
        } else if (facts.get().downloadsUnavailable()) {
            // Sem a contagem não dá para dizer que o uso é alto.
            verdict = Verdict.UNCHECKED;
        } else {
            verdict = Verdict.ESTABLISHED;
        }
        return new PackageCheck(name, verdict, signals, null, unavailable);
    }

    private static RiskSignal compromisedSignal(List<MalwareReport> reports) {
        return new RiskSignal(Kind.COMPROMISED_VERSIONS, reports.stream()
                .flatMap(r -> r.versions().isEmpty() ? Stream.of(r.id()) : r.versions().stream())
                .distinct()
                .collect(Collectors.joining(", ")));
    }

    private static RiskSignal malwareSignal(List<MalwareReport> reports) {
        return new RiskSignal(Kind.MALWARE,
                reports.stream().map(MalwareReport::id).distinct().collect(Collectors.joining(", ")));
    }
}
