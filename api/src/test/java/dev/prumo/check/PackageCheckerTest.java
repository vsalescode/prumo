package dev.prumo.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.MalwareReport;
import dev.prumo.integration.OsvClient;

class PackageCheckerTest {

    private static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");
    private static final RegistryFacts CHALK = new RegistryFacts("5.4.1", Instant.parse("2013-08-03T00:00:00Z"), 40,
            false, null, List.of(), "https://github.com/chalk/chalk", 300_000_000L);
    private static final PopularPackages POPULAR = new PopularPackages();
    private static final LookalikeDetector DETECTOR = new LookalikeDetector(POPULAR);

    private final RegistryLookup registry = mock(RegistryLookup.class);
    private final OsvClient osv = mock(OsvClient.class);

    private PackageChecker checker(int maxPackages, int concurrency, Duration timeout) {
        PackageVerdicts verdicts = new PackageVerdicts(
                new RiskAssessor(POPULAR, DETECTOR, Clock.fixed(NOW, ZoneOffset.UTC)), DETECTOR);
        return new PackageChecker(registry, osv, verdicts, new CheckProperties(maxPackages, concurrency, timeout));
    }

    private final PackageChecker checker = checker(50, 8, Duration.ofSeconds(5));

    @Test
    void answersEachNameInTheOrderGiven() {
        when(registry.facts(CheckEcosystem.NPM, "chalk")).thenReturn(Optional.of(CHALK));
        when(registry.facts(CheckEcosystem.NPM, "lodahs")).thenReturn(Optional.empty());
        when(osv.malware(eq("npm"), anyString())).thenReturn(List.of());

        List<PackageCheck> checks = checker.check(CheckEcosystem.NPM, List.of("lodahs", "chalk"));

        assertThat(checks).extracting(PackageCheck::name).containsExactly("lodahs", "chalk");
        assertThat(checks).extracting(PackageCheck::verdict).containsExactly(Verdict.NOT_FOUND, Verdict.ESTABLISHED);
        assertThat(checks.get(0).suggestion()).isEqualTo("lodash");
    }

    @Test
    void asksTheOsvWithItsEcosystemName() {
        when(registry.facts(CheckEcosystem.PYPI, "pymilvus")).thenReturn(Optional.empty());
        when(osv.malware("PyPI", "pymilvus"))
                .thenReturn(List.of(new MalwareReport("MAL-2026-22228", null, false, false, List.of("3.0.6"))));

        assertThat(checker.check(CheckEcosystem.PYPI, List.of("pymilvus")))
                .singleElement().extracting(PackageCheck::verdict).isEqualTo(Verdict.MALICIOUS);
    }

    @Test
    void oneServiceFailingOnlyAffectsTheNamesItFailedFor() {
        when(registry.facts(any(), anyString())).thenReturn(Optional.of(CHALK));
        when(osv.malware("npm", "chalk")).thenReturn(List.of());
        when(osv.malware("npm", "debug"))
                .thenThrow(new ExternalServiceException(ExternalService.OSV_CHECK, "timeout", null));

        List<PackageCheck> checks = checker.check(CheckEcosystem.NPM, List.of("chalk", "debug"));

        assertThat(checks.get(0).verdict()).isEqualTo(Verdict.ESTABLISHED);
        assertThat(checks.get(1).verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(checks.get(1).unavailable()).containsExactly("OSV.dev");
    }

    @Test
    void failureInsideTheRegistryLookupNamesTheServiceThatFailed() {
        when(registry.facts(CheckEcosystem.NPM, "chalk"))
                .thenThrow(new ExternalServiceException(ExternalService.NPM_DOWNLOADS, "503", null));
        when(osv.malware("npm", "chalk")).thenReturn(List.of());

        assertThat(checker.check(CheckEcosystem.NPM, List.of("chalk")).get(0).unavailable())
                .containsExactly("npm downloads");
    }

    @Test
    void bugInsideALookupStillLeavesThePackageWithoutVerdict() {
        when(registry.facts(CheckEcosystem.NPM, "chalk")).thenThrow(new IllegalStateException("bug"));
        when(osv.malware("npm", "chalk")).thenReturn(List.of());

        PackageCheck check = checker.check(CheckEcosystem.NPM, List.of("chalk")).get(0);

        assertThat(check.verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(check.unavailable()).containsExactly("npm registry");
    }

    @Test
    void answerAfterTheDeadlineCountsAsNoAnswer() {
        PackageChecker hurried = checker(50, 8, Duration.ofMillis(200));
        when(registry.facts(CheckEcosystem.NPM, "chalk")).thenAnswer(invocation -> {
            Thread.sleep(5_000);
            return Optional.of(CHALK);
        });
        when(osv.malware("npm", "chalk")).thenReturn(List.of());

        long start = System.nanoTime();
        PackageCheck check = hurried.check(CheckEcosystem.NPM, List.of("chalk")).get(0);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(check.verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(check.unavailable()).containsExactly("npm registry");
    }

    @Test
    void deadlineNeitherInterruptsCallsInFlightNorStartsQueuedOnes() throws InterruptedException {
        PackageChecker hurried = checker(50, 1, Duration.ofMillis(100));
        AtomicInteger calls = new AtomicInteger();
        AtomicBoolean interrupted = new AtomicBoolean();
        CountDownLatch finished = new CountDownLatch(1);
        when(registry.facts(any(), anyString())).thenAnswer(invocation -> {
            calls.incrementAndGet();
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                interrupted.set(true);
            }
            finished.countDown();
            return Optional.of(CHALK);
        });
        when(osv.malware(anyString(), anyString())).thenReturn(List.of());

        List<PackageCheck> checks = hurried.check(CheckEcosystem.NPM, List.of("chalk", "debug", "ms"));

        assertThat(checks).extracting(PackageCheck::verdict).containsOnly(Verdict.UNCHECKED);
        assertThat(finished.await(2, TimeUnit.SECONDS)).isTrue();
        Thread.sleep(200);
        assertThat(interrupted).isFalse();
        assertThat(calls).hasValue(1);
    }

    @Test
    void neverRunsMoreLookupsAtOnceThanAllowed() {
        PackageChecker limited = checker(50, 3, Duration.ofSeconds(10));
        AtomicInteger running = new AtomicInteger();
        AtomicInteger peak = new AtomicInteger();
        // As duas consultas de cada nome dividem o mesmo limite, então as duas contam no pico.
        when(registry.facts(any(), anyString())).thenAnswer(invocation -> {
            peak.accumulateAndGet(running.incrementAndGet(), Math::max);
            Thread.sleep(20);
            running.decrementAndGet();
            return Optional.of(CHALK);
        });
        when(osv.malware(anyString(), anyString())).thenAnswer(invocation -> {
            peak.accumulateAndGet(running.incrementAndGet(), Math::max);
            Thread.sleep(20);
            running.decrementAndGet();
            return List.of();
        });
        List<String> names = IntStream.range(0, 20).mapToObj(i -> "pkg-" + i).toList();

        assertThat(limited.check(CheckEcosystem.NPM, names)).hasSize(20);
        assertThat(peak.get()).isEqualTo(3);
    }

    @Test
    void rejectsInvalidInputBeforeAnyLookup() {
        PackageChecker small = checker(2, 8, Duration.ofSeconds(5));

        assertThatThrownBy(() -> small.check(CheckEcosystem.NPM, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> small.check(CheckEcosystem.NPM, List.of("a1", "b1", "c1")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> small.check(CheckEcosystem.NPM, List.of("chalk", "não é nome")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("não é nome");
        assertThatThrownBy(() -> small.check(CheckEcosystem.PYPI, Collections.singletonList(null)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> small.check(CheckEcosystem.PYPI, List.of("Typing_Extensions", "typing-extensions")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("repetido");
        assertThatThrownBy(() -> small.check(CheckEcosystem.NPM, List.of(" " + "x".repeat(5_000))))
                .isInstanceOf(IllegalArgumentException.class).message().hasSizeLessThan(150);
        assertThatThrownBy(() -> small.check(CheckEcosystem.NPM, List.of("a".repeat(215))))
                .isInstanceOf(InvalidPackageListException.class);
        assertThatThrownBy(() -> small.check(CheckEcosystem.PYPI, List.of("a".repeat(215))))
                .isInstanceOf(InvalidPackageListException.class);
        verifyNoInteractions(registry, osv);
    }
}
