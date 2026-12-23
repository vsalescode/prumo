package dev.prumo.release;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.prumo.Fixtures;
import dev.prumo.integration.EndOfLifeClient;
import dev.prumo.integration.ReleaseCycle;
import dev.prumo.release.CurrentReleases.ProductReleases;
import tools.jackson.databind.json.JsonMapper;

class ReleaseAdviceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

    private static ReleaseCycle cycle(String cycle, String released, String eol, boolean lts) {
        return new ReleaseCycle(cycle, false, eol == null ? null : LocalDate.parse(eol), cycle + ".1",
                LocalDate.parse(released), lts, null, null, null, false);
    }

    @Test
    void recommendsTheNewestLtsAndPointsTheOldestCycleStillSupported() {
        List<ReleaseCycle> node = EndOfLifeClient.parse(JsonMapper.shared()
                .readTree(Fixtures.read("external/eol-nodejs.json")));

        ProductReleases advice = ReleaseAdvice.advise(TrackedProduct.NODEJS, node, TODAY).orElseThrow();

        assertThat(advice.recommended().cycle()).isEqualTo("26");
        assertThat(advice.recommended().latest()).isEqualTo("26.15.1");
        assertThat(advice.recommended().lts()).isTrue();
        assertThat(advice.recommended().eolDate()).isEqualTo(LocalDate.of(2029, 4, 30));
        assertThat(advice.newest()).isNull();
        assertThat(advice.oldestSupported()).isEqualTo("22");
        assertThat(advice.usesLts()).isTrue();
    }

    @Test
    void beforeBecomingLtsTheNewCycleIsOnlyTheNewest() {
        List<ReleaseCycle> node = EndOfLifeClient.parse(JsonMapper.shared()
                .readTree(Fixtures.read("external/eol-nodejs.json")));

        ProductReleases advice = ReleaseAdvice.advise(TrackedProduct.NODEJS, node, LocalDate.of(2026, 9, 1))
                .orElseThrow();

        assertThat(advice.recommended().cycle()).isEqualTo("24");
        assertThat(advice.newest().cycle()).isEqualTo("26");
        assertThat(advice.newest().lts()).isFalse();
    }

    @Test
    void withoutLtsRecommendsTheNewestSupportedCycleAndSkipsUnreleasedOnes() {
        List<ReleaseCycle> python = List.of(
                cycle("3.16", "2027-10-01", "2032-10-31", false),
                cycle("3.15", "2026-10-01", "2031-10-31", false),
                cycle("3.14", "2025-10-07", "2030-10-31", false),
                cycle("3.9", "2020-10-05", "2025-10-31", false));

        ProductReleases advice = ReleaseAdvice.advise(TrackedProduct.PYTHON, python, TODAY).orElseThrow();

        assertThat(advice.recommended().cycle()).isEqualTo("3.15");
        assertThat(advice.newest()).isNull();
        assertThat(advice.oldestSupported()).isEqualTo("3.14");
        assertThat(advice.usesLts()).isFalse();
    }

    @Test
    void cycleWithoutPlannedEndHasNoDateAndASingleSupportedCycleHasNoFloor() {
        List<ReleaseCycle> react = List.of(
                new ReleaseCycle("19", false, null, "19.3.1", LocalDate.parse("2024-12-05"), false, null, null, null, false),
                new ReleaseCycle("18", true, null, "18.3.1", LocalDate.parse("2022-03-29"), false, null, null, null, false));

        ProductReleases advice = ReleaseAdvice.advise(TrackedProduct.REACT, react, TODAY).orElseThrow();

        assertThat(advice.recommended().cycle()).isEqualTo("19");
        assertThat(advice.recommended().eolDate()).isNull();
        assertThat(advice.oldestSupported()).isNull();
    }

    @Test
    void cycleWithoutAnnouncedEndButWhoseSupportEndedIsNotSupported() {
        // O React não anuncia fim de suporte: todo ciclo tem eol false, mas o suporte do 18 acabou quando saiu o 19.
        List<ReleaseCycle> react = EndOfLifeClient.parse(JsonMapper.shared().readTree("""
                [{"cycle":"19","releaseDate":"2024-12-05","eol":false,"support":true,"latest":"19.3.1"},
                 {"cycle":"18","releaseDate":"2022-03-29","eol":false,"support":"2024-12-05","latest":"18.3.1"},
                 {"cycle":"15","releaseDate":"2016-04-07","eol":false,"support":"2020-10-14","latest":"15.7.0"}]"""));
        List<ReleaseCycle> node = EndOfLifeClient.parse(JsonMapper.shared()
                .readTree(Fixtures.read("external/eol-nodejs.json")));

        assertThat(ReleaseAdvice.advise(TrackedProduct.REACT, react, TODAY).orElseThrow().oldestSupported()).isNull();
        // O Node 22 saiu do suporte ativo, mas tem fim anunciado para 2027 e ainda recebe correções de segurança.
        assertThat(ReleaseAdvice.advise(TrackedProduct.NODEJS, node, TODAY).orElseThrow().oldestSupported())
                .isEqualTo("22");
    }

    @Test
    void supportGivenAsFalseEndsTheCycleWhenNoEndIsAnnounced() {
        // O support também vem como booleano: false quer dizer que o suporte ativo acabou, sem data.
        List<ReleaseCycle> cycles = EndOfLifeClient.parse(JsonMapper.shared().readTree("""
                [{"cycle":"3.5","releaseDate":"2024-09-01","eol":false,"support":true,"latest":"3.5.4"},
                 {"cycle":"3.4","releaseDate":"2023-12-28","eol":false,"support":false,"latest":"3.4.38"},
                 {"cycle":"3.3","releaseDate":"2023-05-11","eol":"2031-01-01","support":false,"latest":"3.3.13"}]"""));

        ProductReleases advice = ReleaseAdvice.advise(TrackedProduct.VUE, cycles, TODAY).orElseThrow();

        assertThat(cycles.get(1).isSupported(TODAY)).isFalse();
        // Com fim anunciado, o fim do suporte ativo não tira o ciclo: ele ainda recebe correções de segurança.
        assertThat(cycles.get(2).isSupported(TODAY)).isTrue();
        assertThat(advice.recommended().cycle()).isEqualTo("3.5");
        assertThat(advice.oldestSupported()).isEqualTo("3.3");
    }

    @Test
    void anLtsThatIsAlsoTheOldestSupportedStillShowsTheFloor() {
        // O caso do .NET: o 10 é LTS e o mais antigo com suporte, mas o 11 também tem suporte.
        List<ReleaseCycle> dotnet = List.of(
                cycle("11", "2026-11-10", "2028-05-09", false),
                cycle("10", "2025-11-11", "2028-11-14", true),
                cycle("9", "2024-11-12", "2026-11-10", false));

        ProductReleases advice = ReleaseAdvice.advise(TrackedProduct.DOTNET, dotnet, TODAY).orElseThrow();

        assertThat(advice.recommended().cycle()).isEqualTo("10");
        assertThat(advice.newest().cycle()).isEqualTo("11");
        assertThat(advice.oldestSupported()).isEqualTo("10");
    }

    @Test
    void aProductWithLtsButNoSupportedLtsGetsTheNewestCycleMarkedAsNotLts() {
        List<ReleaseCycle> cycles = List.of(
                cycle("5", "2026-06-01", "2027-06-01", false),
                cycle("4", "2025-06-01", "2027-01-01", false),
                cycle("3", "2022-06-01", "2025-06-01", true));

        ProductReleases advice = ReleaseAdvice.advise(TrackedProduct.DJANGO, cycles, TODAY).orElseThrow();

        assertThat(advice.usesLts()).isTrue();
        assertThat(advice.recommended().cycle()).isEqualTo("5");
        assertThat(advice.recommended().lts()).isFalse();
        assertThat(advice.oldestSupported()).isEqualTo("4");
    }

    @Test
    void noSupportedCycleGivesNoAdvice() {
        List<ReleaseCycle> old = List.of(cycle("1", "2010-01-01", "2012-01-01", false));

        assertThat(ReleaseAdvice.advise(TrackedProduct.GO, old, TODAY)).isEmpty();
    }
}
