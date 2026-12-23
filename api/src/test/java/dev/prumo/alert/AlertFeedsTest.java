package dev.prumo.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.prumo.integration.Advisory;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.GitHubAdvisoryClient;
import dev.prumo.integration.GitHubAdvisoryClient.Type;
import dev.prumo.integration.Severity;

class AlertFeedsTest {

    private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");

    private final GitHubAdvisoryClient github = mock(GitHubAdvisoryClient.class);
    private final MutableClock clock = new MutableClock(START);
    private final AlertFeeds feeds = new AlertFeeds(github, (eco, name) -> Optional.empty(),
            new AlertProperties(true, Duration.ofMinutes(15), 2), clock);

    @Test
    void beforeTheFirstRefreshTheTabIsLoading() {
        assertThatThrownBy(() -> feeds.compromised(AlertEcosystem.NPM))
                .isInstanceOf(AlertsUnavailableException.class)
                .hasMessageContaining("sendo carregados");
    }

    @Test
    void readsComeFromMemoryAndNeverCallTheSource() {
        when(github.recent(any(), anyString())).thenReturn(List.of());
        feeds.refresh();

        for (int i = 0; i < 50; i++) {
            feeds.compromised(AlertEcosystem.NPM);
            feeds.vulnerabilities(AlertEcosystem.PYPI);
        }

        // Uma busca por aba e ecossistema na atualização; as 100 leituras não chamam o GitHub.
        for (AlertEcosystem ecosystem : AlertEcosystem.values()) {
            org.mockito.Mockito.verify(github).recent(Type.MALWARE, ecosystem.github());
            org.mockito.Mockito.verify(github).recent(Type.REVIEWED, ecosystem.github());
        }
        verifyNoMoreInteractions(github);
    }

    @Test
    void vulnerabilitiesKeepOnlyPackagesOfTheEcosystem() {
        when(github.recent(any(), anyString())).thenReturn(List.of());
        when(github.recent(Type.REVIEWED, "pip")).thenReturn(List.of(
                new Advisory("GHSA-q57w-g8rw-8595", "CVE-2026-86600", "u", "Snowflake drivers", null, Severity.HIGH, 8.2,
                        START, List.of(
                                new Advisory.AffectedPackage("npm", "snowflake-sdk", ">= 2.1.1, < 3.3.0", "3.3.0"),
                                new Advisory.AffectedPackage("pip", "snowflake-connector-python", ">= 3.14.1, < 4.7.3", "4.7.3"))),
                new Advisory("GHSA-only-npm", null, "u", "npm only", null, Severity.LOW, null, START, List.of(
                        new Advisory.AffectedPackage("npm", "x", "< 1", "1")))));
        feeds.refresh();

        VulnerabilitiesReport report = feeds.vulnerabilities(AlertEcosystem.PYPI);

        assertThat(report.complete()).isTrue();
        assertThat(report.updatedAt()).isEqualTo(START);
        assertThat(report.vulnerabilities()).singleElement().satisfies(v -> {
            assertThat(v.cveId()).isEqualTo("CVE-2026-86600");
            assertThat(v.packages()).containsExactly(new VulnerabilitiesReport.AffectedPackage(
                    "snowflake-connector-python", ">= 3.14.1, < 4.7.3", "4.7.3"));
        });
    }

    @Test
    void failedRefreshKeepsThePreviousCopyAndWarnsAfterTwoMissedRounds() {
        when(github.recent(any(), anyString())).thenReturn(List.of(
                new Advisory("GHSA-a", null, "u", "Malware in a", null, Severity.CRITICAL, null, START,
                        List.of(new Advisory.AffectedPackage("npm", "a", ">= 0", null)))));
        feeds.refresh();

        when(github.recent(any(), anyString()))
                .thenThrow(new ExternalServiceException(ExternalService.GITHUB_ADVISORIES, "403", null));
        clock.advance(Duration.ofMinutes(15));
        feeds.refresh();

        CompromisedReport afterOne = feeds.compromised(AlertEcosystem.NPM);
        assertThat(afterOne.packages()).hasSize(1);
        assertThat(afterOne.complete()).isTrue();

        clock.advance(Duration.ofMinutes(20));
        CompromisedReport late = feeds.compromised(AlertEcosystem.NPM);
        assertThat(late.complete()).isFalse();
        assertThat(late.updatedAt()).isEqualTo(START);
        assertThat(late.warnings()).singleElement().asString().contains("35 minutos", "não respondeu");
    }

    @Test
    void neverLoadedAndFailingSaysTheSourceIsDown() {
        when(github.recent(any(), anyString()))
                .thenThrow(new ExternalServiceException(ExternalService.GITHUB_ADVISORIES, "403", null));
        feeds.refresh();

        assertThatThrownBy(() -> feeds.vulnerabilities(AlertEcosystem.MAVEN))
                .isInstanceOf(AlertsUnavailableException.class)
                .hasMessageContaining("não respondeu");
    }

    @Test
    void oneEcosystemFailingDoesNotStopTheOthers() {
        when(github.recent(any(), anyString())).thenReturn(List.of());
        when(github.recent(eq(Type.MALWARE), eq("npm")))
                .thenThrow(new ExternalServiceException(ExternalService.GITHUB_ADVISORIES, "500", null));
        feeds.refresh();

        assertThatThrownBy(() -> feeds.compromised(AlertEcosystem.NPM)).isInstanceOf(AlertsUnavailableException.class);
        assertThat(feeds.compromised(AlertEcosystem.PYPI).packages()).isEmpty();
        assertThat(feeds.vulnerabilities(AlertEcosystem.NPM).vulnerabilities()).isEmpty();
    }

    @Test
    void unverifiedPackagesMakeTheTabIncomplete() {
        AlertFeeds failingRegistry = new AlertFeeds(github, (eco, name) -> {
            throw new ExternalServiceException(ExternalService.PYPI, "fora", null);
        }, new AlertProperties(true, Duration.ofMinutes(15), 2), clock);
        when(github.recent(Type.MALWARE, "pip")).thenReturn(List.of(
                new Advisory("GHSA-p", null, "u", "Malware in p", null, Severity.CRITICAL, null, START,
                        List.of(new Advisory.AffectedPackage("pip", "p", "= 1.0", null)))));

        CompromisedReport report = failingRegistry.loadCompromised(AlertEcosystem.PYPI);

        assertThat(report.complete()).isFalse();
        assertThat(report.warnings()).containsExactly("Não deu para conferir no registro o histórico de 1 pacote.");
    }

    static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
