package dev.prumo.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import dev.prumo.analysis.AnalysisReport.DependencyReport;
import dev.prumo.integration.EndOfLifeClient;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.MavenCentralClient;
import dev.prumo.integration.NpmRegistryClient;
import dev.prumo.integration.OsvClient;
import dev.prumo.integration.OsvClient.PackageVersion;
import dev.prumo.integration.ReleaseCycle;
import dev.prumo.integration.Severity;
import dev.prumo.integration.Vulnerability;
import dev.prumo.manifest.Dependency.VersionStatus;
import dev.prumo.manifest.Ecosystem;
import dev.prumo.manifest.InvalidManifestException;
import dev.prumo.manifest.ManifestProperties;
import dev.prumo.manifest.ManifestService;
import dev.prumo.manifest.PackageJsonParser;
import dev.prumo.manifest.PomXmlParser;
import dev.prumo.version.UpdateType;

class AnalysisServiceTest {

    private static final String POM = """
            <project>
              <parent>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-starter-parent</artifactId>
                <version>2.7.18</version>
              </parent>
              <dependencies>
                <dependency>
                  <groupId>org.springframework.boot</groupId>
                  <artifactId>spring-boot-starter-web</artifactId>
                </dependency>
                <dependency>
                  <groupId>org.apache.logging.log4j</groupId>
                  <artifactId>log4j-core</artifactId>
                  <version>2.14.1</version>
                </dependency>
                <dependency>
                  <groupId>com.google.guava</groupId>
                  <artifactId>guava</artifactId>
                  <version>33.4.0-jre</version>
                </dependency>
              </dependencies>
            </project>""";

    private static final Vulnerability LOG4SHELL = new Vulnerability("GHSA-jfh8-c2jp-5v3q",
            "Remote code injection in Log4j", List.of("CVE-2021-44228"), Severity.CRITICAL,
            List.of(new Vulnerability.AffectedRange(Ecosystem.MAVEN, "org.apache.logging.log4j:log4j-core",
                    "2.13.0", "2.15.0")));

    private final MavenCentralClient mavenCentral = mock(MavenCentralClient.class);
    private final NpmRegistryClient npmRegistry = mock(NpmRegistryClient.class);
    private final OsvClient osv = mock(OsvClient.class);
    private final EndOfLifeClient endOfLife = mock(EndOfLifeClient.class);
    private final AnalysisRepository repository = mock(AnalysisRepository.class);

    private AnalysisService service;

    @BeforeEach
    void setUp() {
        service = service(Duration.ofSeconds(5), 300);

        when(mavenCentral.versions("org.springframework.boot", "spring-boot-starter-parent"))
                .thenReturn(Optional.of(List.of("2.7.18", "3.5.0", "4.2.0", "4.3.0-M1")));
        when(mavenCentral.versions("org.springframework.boot", "spring-boot-starter-web"))
                .thenReturn(Optional.of(List.of("2.7.18", "4.2.0")));
        when(mavenCentral.versions("org.apache.logging.log4j", "log4j-core"))
                .thenReturn(Optional.of(List.of("2.14.1", "2.17.1", "2.25.0")));
        when(mavenCentral.versions("com.google.guava", "guava"))
                .thenReturn(Optional.of(List.of("33.4.0-jre", "33.8.0-jre", "33.8.0-android")));

        when(osv.vulnerabilityIds(anyList())).thenAnswer(invocation -> {
            List<PackageVersion> queries = invocation.getArgument(0);
            return queries.stream()
                    .map(q -> q.name().endsWith("log4j-core") ? List.of(LOG4SHELL.id()) : List.<String>of())
                    .toList();
        });
        when(osv.vulnerability(LOG4SHELL.id())).thenReturn(Optional.of(LOG4SHELL));

        when(endOfLife.cycles(anyString())).thenReturn(Optional.empty());
        when(endOfLife.cycles("spring-boot")).thenReturn(Optional.of(List.of(
                new ReleaseCycle("4.2", false, LocalDate.of(2027, 12, 31), "4.2.0"),
                new ReleaseCycle("2.7", false, LocalDate.of(2023, 6, 30), "2.7.18"))));
    }

    @Test
    void buildsTheFullReport() {
        AnalysisReport report = service.analyze(Ecosystem.MAVEN, POM);

        DependencyReport parent = find(report, "org.springframework.boot:spring-boot-starter-parent");
        assertThat(parent.latestVersion()).isEqualTo("4.2.0");
        assertThat(parent.update()).isEqualTo(UpdateType.MAJOR);
        assertThat(parent.support().cycle()).isEqualTo("2.7");
        assertThat(parent.support().endOfLife()).isTrue();

        DependencyReport log4j = find(report, "org.apache.logging.log4j:log4j-core");
        assertThat(log4j.vulnerabilities()).singleElement().satisfies(v -> {
            assertThat(v.severity()).isEqualTo(Severity.CRITICAL);
            assertThat(v.fixedIn()).isEqualTo("2.15.0");
            assertThat(v.url()).isEqualTo("https://osv.dev/vulnerability/GHSA-jfh8-c2jp-5v3q");
        });
        assertThat(log4j.score()).isEqualTo(30); // crítica (-60) e uma minor atrás (-10)

        DependencyReport guava = find(report, "com.google.guava:guava");
        assertThat(guava.latestVersion()).isEqualTo("33.8.0-jre");
        assertThat(guava.update()).isEqualTo(UpdateType.MINOR);
        assertThat(guava.score()).isEqualTo(90);

        DependencyReport web = find(report, "org.springframework.boot:spring-boot-starter-web");
        assertThat(web.versionStatus()).isEqualTo(VersionStatus.INHERITED);
        assertThat(web.resolvedVersion()).isNull();
        assertThat(web.latestVersion()).isEqualTo("4.2.0");
        assertThat(web.update()).isEqualTo(UpdateType.UNKNOWN);
        assertThat(web.score()).isNull();

        assertThat(report.complete()).isTrue();
        assertThat(report.score()).isLessThanOrEqualTo(HealthScore.CRITICAL_VULNERABILITY_CAP);
        assertThat(report.grade()).isEqualTo("F");
        assertThat(report.summary()).isEqualTo(new AnalysisReport.Summary(4, 0, 3, 1, 1, 1));
        assertThat(report.warnings()).singleElement().asString().isEqualTo("1 dependência sem versão exata no arquivo (herdada, não resolvida ou intervalo aberto) não teve a versão comparada.");
        verify(repository).save(any(Analysis.class));
    }

    @Test
    void reportComesOutIncompleteWhenOsvIsDown() {
        when(osv.vulnerabilityIds(anyList())).thenThrow(new ExternalServiceException(
                ExternalService.OSV, "503", new RuntimeException()));

        AnalysisReport report = service.analyze(Ecosystem.MAVEN, POM);

        assertThat(report.complete()).isFalse();
        assertThat(report.warnings()).anyMatch(w -> w.contains("OSV.dev"));
        assertThat(find(report, "org.apache.logging.log4j:log4j-core").vulnerabilities()).isNull();
        assertThat(find(report, "com.google.guava:guava").latestVersion()).isEqualTo("33.8.0-jre");
        assertThat(report.score()).isNotNull();
    }

    @Test
    void slowServiceIsCutAtTheDeadline() {
        service = service(Duration.ofMillis(300), 300);
        when(mavenCentral.versions("com.google.guava", "guava")).thenAnswer(invocation -> {
            Thread.sleep(10_000);
            return Optional.of(List.of("99.0.0-jre"));
        });

        long start = System.nanoTime();
        AnalysisReport report = service.analyze(Ecosystem.MAVEN, POM);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
        assertThat(report.complete()).isFalse();
        assertThat(report.warnings()).anyMatch(w -> w.contains("Maven Central"));
        assertThat(find(report, "com.google.guava:guava").latestVersion()).isNull();
        assertThat(find(report, "org.apache.logging.log4j:log4j-core").latestVersion()).isEqualTo("2.25.0");
    }

    @Test
    void npmRangeThatAlreadyAcceptsTheLatestIsUpToDate() {
        when(npmRegistry.latestVersion("react")).thenReturn(Optional.of("19.3.1"));
        when(npmRegistry.latestVersion("lodash")).thenReturn(Optional.of("4.17.21"));
        when(npmRegistry.latestVersion("@types/node")).thenReturn(Optional.of("26.6.12"));
        when(endOfLife.cycles("react")).thenReturn(Optional.of(List.of(new ReleaseCycle("19", false, null, "19.3.1"))));

        AnalysisReport report = service.analyze(Ecosystem.NPM, """
                {"dependencies":{"react":"^19.0.0","lodash":"4.17.20"},
                 "devDependencies":{"@types/node":"^22.0.0"}}""");

        assertThat(find(report, "react").update()).isEqualTo(UpdateType.NONE);
        assertThat(find(report, "react").support().endOfLife()).isFalse();
        assertThat(find(report, "lodash").update()).isEqualTo(UpdateType.PATCH);
        assertThat(find(report, "@types/node").update()).isEqualTo(UpdateType.MAJOR);
        assertThat(find(report, "@types/node").resolvedVersion()).isEqualTo("22.0.0");
    }

    @Test
    void npmVulnerabilityFixedInsideTheRangeIsListedButDoesNotLowerTheScore() {
        Vulnerability axiosSsrf = new Vulnerability("GHSA-axios", "SSRF", List.of(), Severity.HIGH,
                List.of(new Vulnerability.AffectedRange(Ecosystem.NPM, "axios", "0", "1.8.2")));
        Vulnerability expressRedirect = new Vulnerability("GHSA-express", "Open redirect", List.of(),
                Severity.MEDIUM, List.of(new Vulnerability.AffectedRange(Ecosystem.NPM, "express", "0", "4.19.2")));
        when(npmRegistry.latestVersion("axios")).thenReturn(Optional.of("1.22.0"));
        when(npmRegistry.latestVersion("express")).thenReturn(Optional.of("4.21.2"));
        when(osv.vulnerabilityIds(anyList())).thenAnswer(invocation -> {
            List<PackageVersion> queries = invocation.getArgument(0);
            return queries.stream().map(q -> List.of("GHSA-" + q.name())).toList();
        });
        when(osv.vulnerability("GHSA-axios")).thenReturn(Optional.of(axiosSsrf));
        when(osv.vulnerability("GHSA-express")).thenReturn(Optional.of(expressRedirect));

        AnalysisReport report = service.analyze(Ecosystem.NPM,
                "{\"dependencies\":{\"axios\":\"^1.6.0\",\"express\":\"4.17.1\"}}");

        DependencyReport axios = find(report, "axios");
        assertThat(axios.vulnerabilities()).singleElement().satisfies(v -> {
            assertThat(v.fixedIn()).isEqualTo("1.8.2");
            assertThat(v.fixedWithinRange()).isTrue();
        });
        assertThat(axios.score()).isEqualTo(100);
        assertThat(find(report, "express").vulnerabilities().getFirst().fixedWithinRange()).isFalse();
        assertThat(find(report, "express").score()).isEqualTo(70); // uma minor atrás (-10) e média (-20)
    }

    @Test
    void mavenFixComesInTheFlavorTheProjectUses() {
        Vulnerability guavaDos = new Vulnerability("GHSA-guava", "DoS", List.of(), Severity.HIGH,
                List.of(new Vulnerability.AffectedRange(Ecosystem.MAVEN, "com.google.guava:guava", "4.0",
                        "33.7.2-android")));
        when(osv.vulnerabilityIds(anyList())).thenAnswer(invocation -> {
            List<PackageVersion> queries = invocation.getArgument(0);
            return queries.stream()
                    .map(q -> q.name().equals("com.google.guava:guava") ? List.of("GHSA-guava") : List.<String>of())
                    .toList();
        });
        when(osv.vulnerability("GHSA-guava")).thenReturn(Optional.of(guavaDos));

        AnalysisReport report = service.analyze(Ecosystem.MAVEN, POM);

        assertThat(find(report, "com.google.guava:guava").vulnerabilities().getFirst().fixedIn())
                .isEqualTo("33.7.2-jre");
    }

    @Test
    void rejectsManifestsWithTooManyDependencies() {
        service = service(Duration.ofSeconds(5), 2);

        assertThatThrownBy(() -> service.analyze(Ecosystem.MAVEN, POM))
                .isInstanceOf(InvalidManifestException.class)
                .hasMessageContaining("limite por análise é 2");
    }

    @Test
    void databaseFailureDoesNotLoseTheReport() {
        when(repository.save(any(Analysis.class))).thenThrow(new DataAccessResourceFailureException("fora"));

        assertThat(service.analyze(Ecosystem.MAVEN, POM).score()).isNotNull();
    }

    private AnalysisService service(Duration timeout, int maxDependencies) {
        ManifestService manifests = new ManifestService(List.of(new PomXmlParser(), new PackageJsonParser()),
                new ManifestProperties(200_000));
        Clock clock = Clock.fixed(Instant.parse("2026-12-16T12:00:00Z"), ZoneOffset.UTC);
        return new AnalysisService(manifests, mavenCentral, npmRegistry, osv, endOfLife, repository,
                new AnalysisProperties(maxDependencies, 4, timeout), clock);
    }

    private static DependencyReport find(AnalysisReport report, String coordinate) {
        return report.dependencies().stream()
                .filter(d -> d.coordinate().equals(coordinate))
                .findFirst()
                .orElseThrow();
    }
}
