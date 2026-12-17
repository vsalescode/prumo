package dev.prumo.analysis;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import dev.prumo.analysis.AnalysisReport.DependencyReport;
import dev.prumo.analysis.AnalysisReport.SupportReport;
import dev.prumo.analysis.AnalysisReport.VulnerabilityReport;
import dev.prumo.integration.EndOfLifeClient;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.MavenCentralClient;
import dev.prumo.integration.NpmRegistryClient;
import dev.prumo.integration.OsvClient;
import dev.prumo.integration.OsvClient.PackageVersion;
import dev.prumo.integration.ReleaseCycle;
import dev.prumo.integration.Severity;
import dev.prumo.integration.Vulnerability;
import dev.prumo.manifest.Dependency;
import dev.prumo.manifest.Ecosystem;
import dev.prumo.manifest.InvalidManifestException;
import dev.prumo.manifest.ManifestService;
import dev.prumo.version.MavenVersions;
import dev.prumo.version.NpmVersions;
import dev.prumo.version.UpdateType;
import dev.prumo.version.Versions;

/**
 * Monta o relatório de saúde de um manifesto.
 *
 * <p>As consultas externas rodam em paralelo (virtual threads), com um limite de consultas simultâneas e um
 * prazo para a análise inteira. Se um serviço falha ou estoura o prazo, o relatório sai mesmo assim, sem os
 * dados daquele serviço, marcado como incompleto e com um aviso (docs/adr/0004).
 */
@Service
public class AnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisService.class);

    private final ManifestService manifests;
    private final MavenCentralClient mavenCentral;
    private final NpmRegistryClient npmRegistry;
    private final OsvClient osv;
    private final EndOfLifeClient endOfLife;
    private final AnalysisRepository repository;
    private final AnalysisProperties properties;
    private final Clock clock;

    public AnalysisService(ManifestService manifests, MavenCentralClient mavenCentral, NpmRegistryClient npmRegistry,
                           OsvClient osv, EndOfLifeClient endOfLife, AnalysisRepository repository,
                           AnalysisProperties properties, Clock clock) {
        this.manifests = manifests;
        this.mavenCentral = mavenCentral;
        this.npmRegistry = npmRegistry;
        this.osv = osv;
        this.endOfLife = endOfLife;
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    public AnalysisReport analyze(Ecosystem type, String content) {
        List<Dependency> dependencies = manifests.parse(type, content);
        if (dependencies.size() > properties.maxDependencies()) {
            throw new InvalidManifestException("O manifesto tem " + dependencies.size()
                    + " dependências; o limite por análise é " + properties.maxDependencies() + ".");
        }
        Instant now = clock.instant();
        List<DependencyReport> reports;
        Set<ExternalService> failed;
        try (Lookups lookups = new Lookups(properties)) {
            reports = new Run(type, dependencies, lookups, LocalDate.ofInstant(now, clock.getZone())).reports();
            failed = lookups.failed;
        }
        return finish(type, now, reports, failed);
    }

    private AnalysisReport finish(Ecosystem type, Instant now, List<DependencyReport> reports,
                                  Set<ExternalService> failed) {
        List<Severity> severities = reports.stream()
                .filter(r -> r.vulnerabilities() != null)
                .flatMap(r -> r.vulnerabilities().stream())
                .filter(VulnerabilityReport::countsForScore)
                .map(VulnerabilityReport::severity)
                .toList();
        Integer score = HealthScore.ofProject(reports.stream().map(DependencyReport::score).toList(), severities);
        String grade = HealthScore.grade(score);

        List<String> warnings = new ArrayList<>();
        for (ExternalService service : failed) {
            warnings.add("Não foi possível consultar o " + service.displayName()
                    + " agora; o relatório pode estar incompleto.");
        }
        long withoutVersion = reports.stream().filter(r -> r.resolvedVersion() == null).count();
        if (withoutVersion > 0) {
            warnings.add(withoutVersion == 1
                    ? "1 dependência sem versão exata no arquivo (herdada, não resolvida ou intervalo aberto) "
                            + "não teve a versão comparada."
                    : withoutVersion + " dependências sem versão exata no arquivo (herdada, não resolvida "
                            + "ou intervalo aberto) não tiveram a versão comparada.");
        }

        UUID id = UUID.randomUUID();
        save(new Analysis(id, type, reports.size(), score, grade, now));
        return new AnalysisReport(id, type, now, score, grade, failed.isEmpty(), summary(reports), reports,
                List.copyOf(warnings));
    }

    /** O registro da análise é secundário: se o banco falhar, o relatório sai do mesmo jeito. */
    private void save(Analysis analysis) {
        try {
            repository.save(analysis);
        } catch (DataAccessException e) {
            log.warn("Não foi possível gravar a análise {}: {}", analysis.getId(), e.getMessage());
        }
    }

    private static AnalysisReport.Summary summary(List<DependencyReport> reports) {
        int upToDate = 0;
        int outdated = 0;
        int vulnerable = 0;
        int endOfLife = 0;
        int unknown = 0;
        for (DependencyReport r : reports) {
            boolean hasVulnerabilities = r.vulnerabilities() != null && !r.vulnerabilities().isEmpty();
            boolean unsupported = r.support() != null && r.support().endOfLife();
            if (r.update() == UpdateType.PATCH || r.update() == UpdateType.MINOR || r.update() == UpdateType.MAJOR) {
                outdated++;
            }
            if (hasVulnerabilities) {
                vulnerable++;
            }
            if (unsupported) {
                endOfLife++;
            }
            if (r.score() == null) {
                unknown++;
            } else if (r.update() == UpdateType.NONE && !hasVulnerabilities && !unsupported) {
                upToDate++;
            }
        }
        return new AnalysisReport.Summary(reports.size(), upToDate, outdated, vulnerable, endOfLife, unknown);
    }

    /** Uma análise: dispara as consultas, espera as respostas e monta o relatório de cada dependência. */
    private final class Run {

        private final Ecosystem type;
        private final List<Dependency> dependencies;
        private final Lookups lookups;
        private final LocalDate today;

        /** Versões publicadas por coordenada. */
        private final Map<String, Future<Optional<List<String>>>> published = new LinkedHashMap<>();
        /** Ciclos de suporte por produto do endoflife.date. */
        private final Map<String, Future<Optional<List<ReleaseCycle>>>> cycles = new LinkedHashMap<>();
        /** IDs de vulnerabilidade por pacote e versão, ou {@code null} se o OSV falhou. */
        private Map<PackageVersion, List<String>> vulnerabilityIds;
        /** Detalhe de cada vulnerabilidade encontrada. */
        private final Map<String, Future<Optional<Vulnerability>>> details = new LinkedHashMap<>();

        Run(Ecosystem type, List<Dependency> dependencies, Lookups lookups, LocalDate today) {
            this.type = type;
            this.dependencies = dependencies;
            this.lookups = lookups;
            this.today = today;
        }

        List<DependencyReport> reports() {
            List<PackageVersion> osvQueries = new ArrayList<>();
            for (Dependency dependency : dependencies) {
                if (!isQueryable(dependency)) {
                    continue;
                }
                published.computeIfAbsent(dependency.coordinate(),
                        c -> lookups.submit(() -> publishedVersions(dependency)));
                Optional<String> resolved = resolvedVersion(dependency);
                if (resolved.isPresent()) {
                    PackageVersion query = new PackageVersion(type, dependency.coordinate(), resolved.get());
                    if (!osvQueries.contains(query)) {
                        osvQueries.add(query);
                    }
                    SupportCatalog.productOf(dependency).ifPresent(product ->
                            cycles.computeIfAbsent(product, p -> lookups.submit(() -> endOfLife.cycles(p))));
                }
            }

            // O registro e o endoflife.date já estão rodando; enquanto isso, o OSV.
            vulnerabilityIds = vulnerabilityIds(osvQueries);
            if (vulnerabilityIds != null) {
                vulnerabilityIds.values().stream().flatMap(List::stream).distinct()
                        .forEach(id -> details.put(id, lookups.submit(() -> osv.vulnerability(id))));
            }

            return dependencies.stream().map(this::report).toList();
        }

        private Optional<List<String>> publishedVersions(Dependency dependency) {
            return switch (type) {
                case MAVEN -> mavenCentral.versions(dependency.group(), dependency.name());
                case NPM -> npmRegistry.latestVersion(dependency.coordinate()).map(List::of);
            };
        }

        private Map<PackageVersion, List<String>> vulnerabilityIds(List<PackageVersion> queries) {
            if (queries.isEmpty()) {
                return Map.of();
            }
            List<List<String>> ids = lookups.await(
                    lookups.submit(() -> osv.vulnerabilityIds(queries)), ExternalService.OSV);
            if (ids == null) {
                return null;
            }
            Map<PackageVersion, List<String>> byPackage = new LinkedHashMap<>();
            for (int i = 0; i < queries.size(); i++) {
                byPackage.put(queries.get(i), ids.get(i));
            }
            return byPackage;
        }

        private DependencyReport report(Dependency dependency) {
            String resolved = resolvedVersion(dependency).orElse(null);
            String latest = latestVersion(dependency, resolved);
            UpdateType update = updateType(dependency, resolved, latest);
            List<VulnerabilityReport> vulnerabilities = vulnerabilities(dependency, resolved);
            SupportReport support = support(dependency, resolved);

            List<Severity> counted = vulnerabilities == null ? null : vulnerabilities.stream()
                    .filter(VulnerabilityReport::countsForScore)
                    .map(VulnerabilityReport::severity)
                    .toList();
            Integer score = HealthScore.ofDependency(update, counted, support == null ? null : support.endOfLife());

            return new DependencyReport(dependency.coordinate(), dependency.scope(), dependency.version(),
                    dependency.status(), resolved, latest, update, vulnerabilities, support, score);
        }

        private String latestVersion(Dependency dependency, String resolved) {
            Future<Optional<List<String>>> versions = published.get(dependency.coordinate());
            if (versions == null) {
                return null;
            }
            return lookups.awaitOptional(versions, registryOf(type))
                    .map(found -> switch (type) {
                        case MAVEN -> MavenVersions.latestStable(resolved, found).orElse(null);
                        case NPM -> found.isEmpty() ? null : found.getFirst();
                    })
                    .orElse(null);
        }

        private UpdateType updateType(Dependency dependency, String resolved, String latest) {
            if (resolved == null || latest == null) {
                return UpdateType.UNKNOWN;
            }
            // No npm, "^1.2.3" já instala a 1.9.0: se o intervalo aceita a mais recente, não há atraso.
            if (type == Ecosystem.NPM && NpmVersions.allows(dependency.version(), latest)) {
                return UpdateType.NONE;
            }
            return Versions.updateType(type, resolved, latest);
        }

        /** {@code null} se não deu para consultar: sem versão exata ou com o OSV fora do ar. */
        private List<VulnerabilityReport> vulnerabilities(Dependency dependency, String resolved) {
            if (resolved == null || !isQueryable(dependency) || vulnerabilityIds == null) {
                return null;
            }
            List<String> ids = vulnerabilityIds.getOrDefault(
                    new PackageVersion(type, dependency.coordinate(), resolved), List.of());
            return ids.stream()
                    .map(id -> vulnerabilityReport(id, dependency, resolved))
                    .sorted(Comparator.comparing(VulnerabilityReport::severity))
                    .toList();
        }

        private VulnerabilityReport vulnerabilityReport(String id, Dependency dependency, String resolved) {
            String url = "https://osv.dev/vulnerability/" + id;
            Optional<Vulnerability> found = lookups.awaitOptional(details.get(id), ExternalService.OSV);
            if (found.isEmpty()) {
                return new VulnerabilityReport(id, null, Severity.UNKNOWN, List.of(), null, false, url);
            }
            Vulnerability v = found.get();
            String fixedIn = v.fixedIn(type, dependency.coordinate(), resolved).orElse(null);
            boolean fixedWithinRange = type == Ecosystem.NPM && fixedIn != null
                    && NpmVersions.allows(dependency.version(), fixedIn);
            return new VulnerabilityReport(id, v.summary(), v.severity(), v.aliases(), fixedIn, fixedWithinRange, url);
        }

        private SupportReport support(Dependency dependency, String resolved) {
            Optional<String> product = SupportCatalog.productOf(dependency);
            if (resolved == null || product.isEmpty() || !cycles.containsKey(product.get())) {
                return null;
            }
            return lookups.awaitOptional(cycles.get(product.get()), ExternalService.END_OF_LIFE)
                    .flatMap(found -> ReleaseCycle.of(found, resolved))
                    .map(c -> new SupportReport(product.get(), c.cycle(), c.eolDate(), c.isEndOfLife(today),
                            c.latest()))
                    .orElse(null);
        }

        /** Maven sem groupId não tem como ser consultado. */
        private boolean isQueryable(Dependency dependency) {
            return type == Ecosystem.NPM || dependency.group() != null;
        }

        private Optional<String> resolvedVersion(Dependency dependency) {
            if (dependency.status() != Dependency.VersionStatus.DECLARED) {
                return Optional.empty();
            }
            return Versions.concrete(type, dependency.version());
        }
    }

    private static ExternalService registryOf(Ecosystem type) {
        return switch (type) {
            case MAVEN -> ExternalService.MAVEN_CENTRAL;
            case NPM -> ExternalService.NPM_REGISTRY;
        };
    }

    /**
     * Executor de uma análise: limita as consultas simultâneas, aplica o prazo total e anota quais serviços
     * falharam. Ao fechar, interrompe o que ainda estiver rodando.
     */
    static final class Lookups implements AutoCloseable {

        private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        private final Semaphore permits;
        private final long deadline;
        final Set<ExternalService> failed = EnumSet.noneOf(ExternalService.class);

        Lookups(AnalysisProperties properties) {
            this.permits = new Semaphore(properties.maxConcurrentLookups());
            this.deadline = System.nanoTime() + properties.timeout().toNanos();
        }

        <T> Future<T> submit(Callable<T> lookup) {
            return executor.submit(() -> {
                permits.acquire();
                try {
                    return lookup.call();
                } finally {
                    permits.release();
                }
            });
        }

        /** Resultado da consulta, ou {@code null} se ela falhou ou passou do prazo. */
        <T> T await(Future<T> future, ExternalService service) {
            try {
                return future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            } catch (TimeoutException e) {
                future.cancel(true);
                fail(service, "passou do prazo da análise");
            } catch (ExecutionException e) {
                fail(service, String.valueOf(e.getCause().getMessage()));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                fail(service, "análise interrompida");
            }
            return null;
        }

        /** Para consultas que devolvem {@code Optional}: vazio se a consulta falhou ou não achou nada. */
        <T> Optional<T> awaitOptional(Future<Optional<T>> future, ExternalService service) {
            Optional<T> result = future == null ? null : await(future, service);
            return result == null ? Optional.empty() : result;
        }

        private synchronized void fail(ExternalService service, String reason) {
            if (failed.add(service)) {
                log.warn("{} indisponível durante a análise: {}", service.displayName(), reason);
            }
        }

        @Override
        public void close() {
            executor.shutdownNow();
        }
    }
}
