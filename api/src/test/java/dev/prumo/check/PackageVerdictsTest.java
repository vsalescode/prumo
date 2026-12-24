package dev.prumo.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.prumo.check.RiskSignal.Kind;
import dev.prumo.integration.MalwareReport;

class PackageVerdictsTest {

    private static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");
    private static final Instant YEARS_AGO = Instant.parse("2013-08-03T00:00:00Z");
    private static final PopularPackages POPULAR = new PopularPackages();
    private static final LookalikeDetector DETECTOR = new LookalikeDetector(POPULAR);
    private static final PackageVerdicts VERDICTS = new PackageVerdicts(
            new RiskAssessor(POPULAR, DETECTOR, Clock.fixed(NOW, ZoneOffset.UTC)), DETECTOR);

    private static final RegistryFacts ESTABLISHED = new RegistryFacts("5.4.1", YEARS_AGO, 40, false, null,
            List.of(), "https://github.com/chalk/chalk", 300_000_000L);
    private static final RegistryFacts FRESH = new RegistryFacts("1.0.0", NOW.minus(Duration.ofDays(3)), 1, false,
            null, List.of(), null, null);
    private static final MalwareReport EVERY_VERSION = new MalwareReport("MAL-1", null, true, true, List.of());
    private static final MalwareReport ONE_OLD_VERSION = new MalwareReport("GHSA-1", null, false, false, List.of("0.1.0"));

    private static Lookup<Optional<RegistryFacts>> registry(RegistryFacts facts) {
        return Lookup.ok(Optional.ofNullable(facts));
    }

    private static Lookup<List<MalwareReport>> malware(MalwareReport... reports) {
        return Lookup.ok(List.of(reports));
    }

    private static PackageCheck npm(String name, Lookup<Optional<RegistryFacts>> registry,
                                    Lookup<List<MalwareReport>> malware) {
        return VERDICTS.decide(CheckEcosystem.NPM, name, registry, malware);
    }

    @Test
    void oldWidelyUsedPackageWithoutMalwareIsEstablished() {
        PackageCheck check = npm("chalk", registry(ESTABLISHED), malware());

        assertThat(check.verdict()).isEqualTo(Verdict.ESTABLISHED);
        assertThat(check.signals()).isEmpty();
        assertThat(check.unavailable()).isEmpty();
    }

    @Test
    void notesDoNotTakeAwayEstablished() {
        RegistryFacts deprecated = new RegistryFacts("2.88.2", YEARS_AGO, 100, false, "request has been deprecated",
                List.of("postinstall"), null, 10_000_000L);

        assertThat(npm("request", registry(deprecated), malware()).verdict()).isEqualTo(Verdict.ESTABLISHED);
    }

    @Test
    void newPackageIsSuspicious() {
        PackageCheck check = npm("some-new-lib", registry(FRESH), malware());

        assertThat(check.verdict()).isEqualTo(Verdict.SUSPICIOUS);
        assertThat(check.signals()).extracting(RiskSignal::kind).contains(Kind.NEW, Kind.FEW_DOWNLOADS);
    }

    @Test
    void compromisedOldVersionsMakeAnEstablishedPackageSuspicious() {
        PackageCheck check = npm("chalk", registry(ESTABLISHED), malware(ONE_OLD_VERSION));

        assertThat(check.verdict()).isEqualTo(Verdict.SUSPICIOUS);
        assertThat(check.signals()).containsExactly(new RiskSignal(Kind.COMPROMISED_VERSIONS, "0.1.0"));
    }

    @Test
    void malwareInEveryVersionIsMalicious() {
        assertThat(npm("chalk", registry(ESTABLISHED), malware(EVERY_VERSION)).verdict())
                .isEqualTo(Verdict.MALICIOUS);
    }

    @Test
    void securityHolderIsMaliciousEvenWithoutTheOsv() {
        RegistryFacts holder = new RegistryFacts(RegistryFacts.NPM_SECURITY_HOLDER, YEARS_AGO, 3, false, null,
                List.of(), null, 10L);

        PackageCheck check = npm("gone-bad", registry(holder), Lookup.failed("OSV.dev"));

        assertThat(check.verdict()).isEqualTo(Verdict.MALICIOUS);
        assertThat(check.unavailable()).containsExactly("OSV.dev");
    }

    @Test
    void missingPackageWithMalwareRecordWasRemovedMalware() {
        PackageCheck check = npm("orbitron-cli", registry(null), malware(EVERY_VERSION));

        assertThat(check.verdict()).isEqualTo(Verdict.MALICIOUS);
        assertThat(check.signals()).containsExactly(new RiskSignal(Kind.MALWARE, "MAL-1"));
    }

    @Test
    void missingPackageSuggestsThePopularName() {
        PackageCheck check = npm("lodahs", registry(null), malware());

        assertThat(check.verdict()).isEqualTo(Verdict.NOT_FOUND);
        assertThat(check.suggestion()).isEqualTo("lodash");
    }

    @Test
    void missingPackageIsNotFoundEvenWithoutTheOsv() {
        PackageCheck check = npm("some-made-up-name-xyz", registry(null), Lookup.failed("OSV.dev"));

        assertThat(check.verdict()).isEqualTo(Verdict.NOT_FOUND);
        assertThat(check.suggestion()).isNull();
        assertThat(check.unavailable()).containsExactly("OSV.dev");
    }

    @Test
    void unpublishedPackageDoesNotInstall() {
        RegistryFacts unpublished = new RegistryFacts(null, YEARS_AGO, 3, true, null, List.of(), null, null);

        assertThat(npm("left-behind", registry(unpublished), malware()).verdict()).isEqualTo(Verdict.NOT_FOUND);
        assertThat(npm("left-behind", registry(unpublished), malware(ONE_OLD_VERSION)).verdict())
                .isEqualTo(Verdict.MALICIOUS);
    }

    @Test
    void existingPackageWithoutTheOsvCannotBeCleared() {
        PackageCheck check = npm("chalk", registry(ESTABLISHED), Lookup.failed("OSV.dev"));

        assertThat(check.verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(check.unavailable()).containsExactly("OSV.dev");
    }

    @Test
    void registryFailureIsUncheckedUnlessMalwareCoversEveryVersion() {
        Lookup<Optional<RegistryFacts>> down = Lookup.failed("npm registry");

        assertThat(npm("chalk", down, malware()).verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(npm("chalk", down, malware(EVERY_VERSION)).verdict()).isEqualTo(Verdict.MALICIOUS);
        assertThat(npm("chalk", down, malware(new MalwareReport("MAL-3", null, false, true, List.of()))).verdict())
                .isEqualTo(Verdict.MALICIOUS);
    }

    @Test
    void registryDownWithMalwareInListedVersionsStaysOpenButSaysSo() {
        PackageCheck check = npm("termtint", Lookup.failed("npm registry"),
                malware(new MalwareReport("MAL-2026-22296", null, false, false, List.of("1.0.0", "1.0.1")),
                        new MalwareReport("GHSA-x", null, false, false, List.of())));

        assertThat(check.verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(check.signals()).containsExactly(new RiskSignal(Kind.COMPROMISED_VERSIONS, "1.0.0, 1.0.1, GHSA-x"));
    }

    @Test
    void downloadsDownDoNotHideTheSecurityHolder() {
        RegistryFacts holder = new RegistryFacts(RegistryFacts.NPM_SECURITY_HOLDER, NOW.minus(Duration.ofDays(5)), 4,
                false, null, List.of(), null, null, true);

        PackageCheck check = npm("termtint", registry(holder), malware(ONE_OLD_VERSION));

        assertThat(check.verdict()).isEqualTo(Verdict.MALICIOUS);
        assertThat(check.unavailable()).containsExactly("npm downloads");
        assertThat(check.signals()).extracting(RiskSignal::kind).doesNotContain(Kind.FEW_DOWNLOADS);
    }

    @Test
    void withoutDownloadsAnOldPackageCannotBeEstablishedButANewOneIsStillSuspicious() {
        RegistryFacts old = new RegistryFacts("5.4.1", YEARS_AGO, 40, false, null, List.of(),
                "https://github.com/chalk/chalk", null, true);
        RegistryFacts fresh = new RegistryFacts("1.0.0", NOW.minus(Duration.ofDays(3)), 1, false, null, List.of(),
                "https://github.com/x/y", null, true);

        assertThat(npm("chalk", registry(old), malware()).verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(npm("some-new-lib", registry(fresh), malware()).verdict()).isEqualTo(Verdict.SUSPICIOUS);
    }

    @Test
    void bothServicesDownIsUncheckedAndNamesBoth() {
        PackageCheck check = npm("chalk", Lookup.failed("npm registry"), Lookup.failed("OSV.dev"));

        assertThat(check.verdict()).isEqualTo(Verdict.UNCHECKED);
        assertThat(check.unavailable()).containsExactly("npm registry", "OSV.dev");
    }
}
