package dev.prumo.alert;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import dev.prumo.alert.VulnerabilitiesReport.AffectedPackage;
import dev.prumo.alert.VulnerabilitiesReport.RecentVulnerability;
import dev.prumo.integration.Advisory;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.GitHubAdvisoryClient;

/**
 * Guarda pronta, na memória, a última versão de cada aba de alertas, por ecossistema.
 *
 * <p>Quem busca nas fontes é só {@link #refresh()}, chamado pela atualização agendada. A requisição do usuário
 * lê a cópia guardada e nunca sai para a internet nem toca o banco, então o custo não cresce com o número de
 * pessoas olhando. Se uma atualização falha, a cópia anterior continua no ar, marcada como incompleta depois
 * de duas atualizações perdidas. As seis cópias juntas ficam em torno de 1 MB.
 */
@Service
@EnableConfigurationProperties(AlertProperties.class)
public class AlertFeeds {

    private static final Logger log = LoggerFactory.getLogger(AlertFeeds.class);

    private final GitHubAdvisoryClient github;
    private final CompromisedClassifier classifier;
    private final AlertProperties properties;
    private final Clock clock;

    private final Map<AlertEcosystem, CompromisedReport> compromised = new ConcurrentHashMap<>();
    private final Map<AlertEcosystem, VulnerabilitiesReport> vulnerabilities = new ConcurrentHashMap<>();
    /** Abas ({@code feed|ecossistema}) cuja última atualização falhou. */
    private final Set<String> failures = ConcurrentHashMap.newKeySet();

    @Autowired
    public AlertFeeds(GitHubAdvisoryClient github, PackageHistories histories, AlertProperties properties, Clock clock) {
        this(github, histories::lookup, properties, clock);
    }

    AlertFeeds(GitHubAdvisoryClient github, CompromisedClassifier.HistoryLookup histories, AlertProperties properties,
               Clock clock) {
        this.github = github;
        this.classifier = new CompromisedClassifier(histories, properties.maxConcurrentLookups());
        this.properties = properties;
        this.clock = clock;
    }

    public CompromisedReport compromised(AlertEcosystem ecosystem) {
        CompromisedReport report = compromised.get(ecosystem);
        if (report == null) {
            throw unavailable("compromised", ecosystem);
        }
        List<String> lag = lagWarning(report.updatedAt());
        if (lag.isEmpty()) {
            return report;
        }
        return new CompromisedReport(report.ecosystem(), report.updatedAt(), false, concat(lag, report.warnings()),
                report.packages());
    }

    public VulnerabilitiesReport vulnerabilities(AlertEcosystem ecosystem) {
        VulnerabilitiesReport report = vulnerabilities.get(ecosystem);
        if (report == null) {
            throw unavailable("vulnerabilities", ecosystem);
        }
        List<String> lag = lagWarning(report.updatedAt());
        if (lag.isEmpty()) {
            return report;
        }
        return new VulnerabilitiesReport(report.ecosystem(), report.updatedAt(), false, concat(lag, report.warnings()),
                report.vulnerabilities());
    }

    /** Busca as duas abas de todos os ecossistemas. Uma falha não impede as outras. */
    public void refresh() {
        for (AlertEcosystem ecosystem : AlertEcosystem.values()) {
            run("compromised", ecosystem, () -> compromised.put(ecosystem, loadCompromised(ecosystem)));
            run("vulnerabilities", ecosystem, () -> vulnerabilities.put(ecosystem, loadVulnerabilities(ecosystem)));
        }
    }

    private void run(String feed, AlertEcosystem ecosystem, Runnable load) {
        String key = feed + "|" + ecosystem;
        try {
            load.run();
            failures.remove(key);
        } catch (RuntimeException e) {
            failures.add(key);
            log.warn("Atualização de {} ({}) falhou: {}", feed, ecosystem, e.toString());
        }
    }

    CompromisedReport loadCompromised(AlertEcosystem ecosystem) {
        Instant now = clock.instant();
        List<Advisory> advisories = github.recent(GitHubAdvisoryClient.Type.MALWARE, ecosystem.github());
        CompromisedClassifier.Result result = classifier.classify(ecosystem, advisories);
        List<String> warnings = result.unverified() == 0 ? List.of()
                : List.of("Não deu para conferir no registro o histórico de " + result.unverified()
                        + (result.unverified() == 1 ? " pacote" : " pacotes") + ".");
        return new CompromisedReport(ecosystem, now, warnings.isEmpty(), warnings, result.packages());
    }

    VulnerabilitiesReport loadVulnerabilities(AlertEcosystem ecosystem) {
        Instant now = clock.instant();
        List<RecentVulnerability> items = new ArrayList<>();
        for (Advisory advisory : github.recent(GitHubAdvisoryClient.Type.REVIEWED, ecosystem.github())) {
            List<AffectedPackage> packages = advisory.packages().stream()
                    .filter(p -> ecosystem.github().equals(p.ecosystem()))
                    .map(p -> new AffectedPackage(p.name(), p.vulnerableRange(), p.firstPatched()))
                    .toList();
            if (!packages.isEmpty()) {
                items.add(new RecentVulnerability(advisory.id(), advisory.cveId(), advisory.summary(),
                        advisory.severity(), advisory.cvssScore(), advisory.publishedAt(), advisory.url(), packages));
            }
        }
        return new VulnerabilitiesReport(ecosystem, now, true, List.of(), List.copyOf(items));
    }

    /** Aviso quando a cópia servida perdeu pelo menos duas atualizações seguidas. */
    private List<String> lagWarning(Instant updatedAt) {
        Duration age = Duration.between(updatedAt, clock.instant());
        if (age.compareTo(properties.refreshInterval().multipliedBy(2)) <= 0) {
            return List.of();
        }
        return List.of("Esta lista é de " + age.toMinutes() + " minutos atrás: o "
                + ExternalService.GITHUB_ADVISORIES.displayName() + " não respondeu às últimas atualizações.");
    }

    private AlertsUnavailableException unavailable(String feed, AlertEcosystem ecosystem) {
        boolean failed = failures.contains(feed + "|" + ecosystem);
        return new AlertsUnavailableException(failed
                ? "O " + ExternalService.GITHUB_ADVISORIES.displayName() + " não respondeu. Tente de novo em alguns minutos."
                : "Os alertas ainda estão sendo carregados. Tente de novo em alguns segundos.");
    }

    private static List<String> concat(List<String> first, List<String> second) {
        List<String> all = new ArrayList<>(first);
        all.addAll(second);
        return List.copyOf(all);
    }
}
