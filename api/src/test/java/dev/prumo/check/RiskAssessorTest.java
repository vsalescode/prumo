package dev.prumo.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.prumo.check.RiskSignal.Kind;
import dev.prumo.integration.MalwareReport;

class RiskAssessorTest {

    private static final Instant NOW = Instant.parse("2026-12-23T12:00:00Z");
    private static final Instant YEARS_AGO = Instant.parse("2013-08-03T00:00:00Z");
    private static final PopularPackages POPULAR = new PopularPackages();
    private static final RiskAssessor ASSESSOR =
            new RiskAssessor(POPULAR, new LookalikeDetector(POPULAR), Clock.fixed(NOW, ZoneOffset.UTC));
    private static final String REPO = "https://github.com/x/y";

    private static RegistryFacts npm(String latest, Instant first, Long downloads) {
        return new RegistryFacts(latest, first, 10, false, null, List.of(), REPO, downloads);
    }

    private static RegistryFacts pypi(String latest, Instant first) {
        return new RegistryFacts(latest, first, 10, false, null, List.of(), REPO, null);
    }

    private static List<Kind> kinds(List<RiskSignal> signals) {
        return signals.stream().map(RiskSignal::kind).toList();
    }

    @Test
    void oldAndWidelyUsedPackageHasNoSignal() {
        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "chalk", npm("5.4.1", YEARS_AGO, 300_000_000L), List.of()))
                .isEmpty();
        assertThat(ASSESSOR.assess(CheckEcosystem.PYPI, "six", pypi("1.17.0", YEARS_AGO), List.of())).isEmpty();
    }

    @Test
    void newPackageCountsItsDays() {
        RegistryFacts facts = npm("1.0.0", NOW.minus(Duration.ofDays(29)), 5_000L);

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "some-new-lib", facts, List.of()))
                .containsExactly(new RiskSignal(Kind.NEW, "29"));
    }

    @Test
    void thirtyDaysIsNoLongerNew() {
        RegistryFacts facts = npm("1.0.0", NOW.minus(Duration.ofDays(30)), 5_000L);

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "some-new-lib", facts, List.of())).isEmpty();
    }

    @Test
    void unknownPublicationDateCannotProveAge() {
        assertThat(ASSESSOR.assess(CheckEcosystem.PYPI, "six", pypi(null, null), List.of()))
                .containsExactly(new RiskSignal(Kind.NEW, null));
    }

    @Test
    void npmBelowAThousandOrWithoutCountIsFewDownloads() {
        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "ape-tmpl", npm("1.0.0", YEARS_AGO, 999L), List.of()))
                .containsExactly(new RiskSignal(Kind.FEW_DOWNLOADS, "999"));
        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "article-steep", npm("1.0.0", YEARS_AGO, null), List.of()))
                .containsExactly(new RiskSignal(Kind.FEW_DOWNLOADS, null));
        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "ape-tmpl", npm("1.0.0", YEARS_AGO, 1_000L), List.of()))
                .isEmpty();
    }

    @Test
    void pypiOutsideThePopularListIsLittleUsed() {
        assertThat(kinds(ASSESSOR.assess(CheckEcosystem.PYPI, "some-unlisted-project-xyz", pypi("1.0", YEARS_AGO),
                List.of()))).containsExactly(Kind.LITTLE_USED);
    }

    @Test
    void malwareInEveryVersionCondemnsAnEstablishedPackageToo() {
        MalwareReport all = new MalwareReport("MAL-1", null, true, true, List.of());

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "chalk", npm("5.4.1", YEARS_AGO, 300_000_000L),
                List.of(all))).containsExactly(new RiskSignal(Kind.MALWARE, "MAL-1"));
    }

    @Test
    void hijackedOldVersionsOfAnEstablishedPackageStayCompromisedVersions() {
        MalwareReport hijack = new MalwareReport("GHSA-pjwm-rvh2-c87w", "Embedded malware in ua-parser-js", false, false,
                List.of("0.7.29", "0.8.0", "1.0.0"));

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "ua-parser-js", npm("2.0.6", YEARS_AGO, 20_000_000L),
                List.of(hijack))).containsExactly(new RiskSignal(Kind.COMPROMISED_VERSIONS, "0.7.29, 0.8.0, 1.0.0"));
    }

    @Test
    void malwareInTheVersionInstalledTodayCondemnsThePackage() {
        MalwareReport current = new MalwareReport("MAL-2026-22228", null, false, false, List.of("3.0.6"));

        assertThat(kinds(ASSESSOR.assess(CheckEcosystem.PYPI, "pymilvus", pypi("3.0.6", YEARS_AGO),
                List.of(current)))).containsExactly(Kind.MALWARE);
        assertThat(kinds(ASSESSOR.assess(CheckEcosystem.PYPI, "pymilvus", pypi("2.6.4", YEARS_AGO),
                List.of(current)))).containsExactly(Kind.COMPROMISED_VERSIONS);
    }

    @Test
    void openRangeCondemnsAnEstablishedPackageEvenWhenItStartsLater() {
        // Faixa a partir da 2.0.0 sem fim: a versão de hoje e as próximas estão dentro.
        MalwareReport open = new MalwareReport("MAL-3", null, false, true, List.of());

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "chalk", npm("5.4.1", YEARS_AGO, 300_000_000L),
                List.of(open))).containsExactly(new RiskSignal(Kind.MALWARE, "MAL-3"));
    }

    @Test
    void closedRangeWithoutVersionListIsNotDropped() {
        MalwareReport ranged = new MalwareReport("GHSA-x", null, false, false, List.of());

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "chalk", npm("5.4.1", YEARS_AGO, 300_000_000L),
                List.of(ranged))).containsExactly(new RiskSignal(Kind.COMPROMISED_VERSIONS, "GHSA-x"));
    }

    @Test
    void malwareInSomeVersionsOfANewPackageCondemnsThePackage() {
        // O termtint lista as três versões que tinha, e o npm já o trocou pelo marcador.
        MalwareReport termtint = new MalwareReport("MAL-2026-22296", null, false, false, List.of("1.0.1", "1.0.2", "1.0.0"));
        RegistryFacts facts = npm(RegistryFacts.NPM_SECURITY_HOLDER, NOW.minus(Duration.ofDays(5)), 752L);

        assertThat(kinds(ASSESSOR.assess(CheckEcosystem.NPM, "termtint", facts, List.of(termtint))))
                .containsExactly(Kind.REMOVED_BY_NPM, Kind.NEW, Kind.FEW_DOWNLOADS, Kind.MALWARE);
    }

    @Test
    void lookalikeOnlyCountsWhenUsageIsUnproven() {
        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "lodahs", npm("1.0.0", NOW.minus(Duration.ofDays(3)), 40L),
                List.of())).contains(new RiskSignal(Kind.LOOKALIKE, "lodash"));
        assertThat(kinds(ASSESSOR.assess(CheckEcosystem.NPM, "lodahs", npm("1.0.0", YEARS_AGO, 50_000L), List.of())))
                .doesNotContain(Kind.LOOKALIKE);
    }

    @Test
    void madeUpScopeOverAPopularNameLooksAlike() {
        RegistryFacts fresh = npm("1.0.0", NOW.minus(Duration.ofDays(2)), null);

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "@evil/lodash", fresh, List.of()))
                .contains(new RiskSignal(Kind.LOOKALIKE, "lodash"));
        assertThat(kinds(ASSESSOR.assess(CheckEcosystem.NPM, "@types/lodash",
                npm("4.17.13", YEARS_AGO, 10_000_000L), List.of()))).isEmpty();
    }

    @Test
    void notesComeAfterTheRiskAndDoNotNeedUnprovenUsage() {
        RegistryFacts facts = new RegistryFacts("0.17.0", YEARS_AGO, 100, false, "use esbuild-wasm",
                List.of("postinstall"), null, 50_000_000L);

        assertThat(ASSESSOR.assess(CheckEcosystem.NPM, "esbuild", facts, List.of())).containsExactly(
                new RiskSignal(Kind.INSTALL_SCRIPTS, "postinstall"),
                new RiskSignal(Kind.NO_REPOSITORY, null),
                new RiskSignal(Kind.DEPRECATED, "use esbuild-wasm"));
    }
}
