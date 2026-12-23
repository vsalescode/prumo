package dev.prumo.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import dev.prumo.integration.EndOfLifeClient;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.ReleaseCycle;
import dev.prumo.release.CurrentReleases.ProductReleases;

class ReleaseCatalogTest {

    private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");
    private static final List<ReleaseCycle> CYCLES = cycles("2.1.0");
    private static final List<ReleaseCycle> ALL_ENDED = List.of(new ReleaseCycle("1", true, null, "1.9.0",
            LocalDate.of(2015, 1, 1), false, null, null, null, false));

    private final EndOfLifeClient endOfLife = mock(EndOfLifeClient.class);
    private final MutableClock clock = new MutableClock(START);
    private final ReleaseCatalog catalog = new ReleaseCatalog(endOfLife,
            new ReleaseProperties(true, Duration.ofHours(1), Duration.ofMinutes(5)), clock);

    private static List<ReleaseCycle> cycles(String latest) {
        return List.of(new ReleaseCycle("2", false, LocalDate.of(2030, 1, 1), latest, LocalDate.of(2025, 1, 1),
                false, null, null, null, false));
    }

    private static ExternalServiceException timeout() {
        return new ExternalServiceException(ExternalService.END_OF_LIFE_RELEASES, "timeout", null);
    }

    @Test
    void beforeTheFirstRefreshThePanelIsLoading() {
        assertThatThrownBy(catalog::current)
                .isInstanceOf(ReleasesUnavailableException.class)
                .hasMessageContaining("sendo carregadas");
    }

    @Test
    void readsComeFromMemoryInTheOrderOfTheProductList() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();

        for (int i = 0; i < 20; i++) {
            catalog.current();
        }

        CurrentReleases current = catalog.current();
        assertThat(current.complete()).isTrue();
        assertThat(current.updatedAt()).isEqualTo(START);
        assertThat(current.products()).extracting(ProductReleases::product).containsExactly(TrackedProduct.values());
        // Uma consulta por produto na atualização; as leituras não chamam o endoflife.date.
        verify(endOfLife, times(TrackedProduct.values().length)).releaseCycles(anyString());
    }

    @Test
    void aProductThatFailsOrHasNoSupportedCycleIsLeftOutAndNamedInTheWarnings() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        when(endOfLife.releaseCycles("go")).thenThrow(timeout());
        when(endOfLife.releaseCycles("php")).thenReturn(Optional.empty());

        catalog.refresh();

        CurrentReleases current = catalog.current();
        assertThat(current.complete()).isFalse();
        assertThat(current.products()).extracting(ProductReleases::product)
                .doesNotContain(TrackedProduct.GO, TrackedProduct.PHP);
        assertThat(current.warnings()).containsExactly(
                "Não deu para carregar Go agora.",
                "O endoflife.date não trouxe versão com suporte de PHP agora.");
    }

    @Test
    void whenEverythingFailsThePanelSaysTheSourceDidNotAnswer() {
        when(endOfLife.releaseCycles(anyString())).thenThrow(timeout());

        catalog.refresh();

        assertThatThrownBy(catalog::current)
                .isInstanceOf(ReleasesUnavailableException.class)
                .hasMessageContaining("não respondeu");
    }

    @Test
    void whenTheSourceAnswersWithoutAnySupportedCycleThePanelDoesNotBlameIt() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(ALL_ENDED));

        catalog.refresh();

        assertThatThrownBy(catalog::current)
                .isInstanceOf(ReleasesUnavailableException.class)
                .hasMessageContaining("não trouxe nenhuma versão com suporte")
                .message().doesNotContain("não respondeu");
    }

    @Test
    void aFailedRefreshKeepsThePreviousCopyAndWarnsWhenItGetsOld() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        when(endOfLife.releaseCycles(anyString())).thenThrow(timeout());

        clock.advance(Duration.ofHours(3));
        catalog.refresh();

        CurrentReleases current = catalog.current();
        assertThat(current.products()).hasSize(TrackedProduct.values().length);
        assertThat(current.complete()).isFalse();
        assertThat(current.updatedAt()).isEqualTo(START);
        assertThat(current.warnings()).singleElement().asString().startsWith("Estas versões são de 3 horas");
    }

    @Test
    void oneProductFailingWhileTheOthersRefreshIsNamedAsStale() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        when(endOfLife.releaseCycles("go")).thenThrow(timeout());

        for (int hour = 0; hour < 3; hour++) {
            clock.advance(Duration.ofHours(1));
            catalog.refresh();
        }

        CurrentReleases current = catalog.current();
        // O Go continua com a versão anterior, mas a resposta não finge que ele foi atualizado.
        assertThat(current.products()).extracting(ProductReleases::product).contains(TrackedProduct.GO);
        assertThat(current.complete()).isFalse();
        assertThat(current.updatedAt()).isEqualTo(START);
        assertThat(current.warnings()).singleElement().asString()
                .startsWith("As versões de Go são de 3 horas atrás");
    }

    @Test
    void staleProductsOfDifferentAgesEachShowTheirOwnAge() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        when(endOfLife.releaseCycles("go")).thenThrow(timeout());
        clock.advance(Duration.ofHours(2));
        catalog.refresh();
        when(endOfLife.releaseCycles("php")).thenThrow(timeout());

        for (int hour = 0; hour < 3; hour++) {
            clock.advance(Duration.ofHours(1));
            catalog.refresh();
        }

        // O Go parou de responder às 10h e o PHP às 13h; às 15h, um tem 5 horas e o outro, 3.
        assertThat(catalog.current().warnings()).singleElement().asString()
                .isEqualTo("Versões atrasadas, porque o endoflife.date não respondeu às últimas atualizações: "
                        + "Go (5 horas), PHP (3 horas).");
    }

    @Test
    void aProductThatLostSupportLeavesThePanelInsteadOfKeepingTheOldAdvice() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        when(endOfLife.releaseCycles("php")).thenReturn(Optional.of(ALL_ENDED));
        when(endOfLife.releaseCycles("go")).thenReturn(Optional.empty());

        catalog.refresh();

        CurrentReleases current = catalog.current();
        assertThat(current.products()).extracting(ProductReleases::product)
                .doesNotContain(TrackedProduct.PHP, TrackedProduct.GO);
        assertThat(current.warnings()).singleElement().asString().contains("Go, PHP");
    }

    @Test
    void aReadDuringARefreshSeesOnlyThePreviousRound() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        AtomicReference<CurrentReleases> duringRefresh = new AtomicReference<>();
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(cycles("2.2.0")));
        // O MySQL é o último da lista: quando ele é consultado, os outros 14 já têm a versão nova.
        when(endOfLife.releaseCycles("mysql")).thenAnswer(invocation -> {
            duringRefresh.set(catalog.current());
            return Optional.of(cycles("2.2.0"));
        });

        clock.advance(Duration.ofHours(1));
        catalog.refresh();

        assertThat(duringRefresh.get().products()).extracting(p -> p.recommended().latest()).containsOnly("2.1.0");
        assertThat(catalog.current().products()).extracting(p -> p.recommended().latest()).containsOnly("2.2.0");
        assertThat(catalog.current().updatedAt()).isEqualTo(START.plus(Duration.ofHours(1)));
    }

    @Test
    void theFirstRoundIsDueRightAway() {
        assertThat(catalog.refreshDue()).isTrue();
    }

    @Test
    void afterACleanRoundTheNextOneWaitsTheFullInterval() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();

        clock.advance(Duration.ofMinutes(59));
        assertThat(catalog.refreshDue()).isFalse();
        clock.advance(Duration.ofMinutes(1));
        assertThat(catalog.refreshDue()).isTrue();
    }

    @Test
    void aFailedFirstLoadIsRetriedAfterFiveMinutesInsteadOfAnHour() {
        when(endOfLife.releaseCycles(anyString())).thenThrow(timeout());
        catalog.refresh();
        assertThatThrownBy(catalog::current).isInstanceOf(ReleasesUnavailableException.class);

        clock.advance(Duration.ofMinutes(4));
        assertThat(catalog.refreshDue()).isFalse();
        clock.advance(Duration.ofMinutes(1));
        assertThat(catalog.refreshDue()).isTrue();

        reset(endOfLife);
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        assertThat(catalog.current().complete()).isTrue();
        assertThat(catalog.refreshDue()).isFalse();
    }

    @Test
    void aProductThatKeptItsPreviousVersionStillAsksForAnEarlyRetry() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        clock.advance(Duration.ofHours(1));
        when(endOfLife.releaseCycles("go")).thenThrow(timeout());
        catalog.refresh();

        clock.advance(Duration.ofMinutes(5));
        assertThat(catalog.refreshDue()).isTrue();
    }

    @Test
    void aProductWithoutSupportedCyclesDoesNotCauseEarlyRetries() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        when(endOfLife.releaseCycles("go")).thenReturn(Optional.of(ALL_ENDED));
        catalog.refresh();

        clock.advance(Duration.ofMinutes(5));
        assertThat(catalog.refreshDue()).isFalse();
    }

    @Test
    void aFailureThatDoesNotGoAwayWaitsLongerEachRoundUpToTheNormalInterval() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        when(endOfLife.releaseCycles("go")).thenThrow(timeout());

        for (Duration expected : List.of(Duration.ofMinutes(5), Duration.ofMinutes(10), Duration.ofMinutes(20),
                Duration.ofMinutes(40), Duration.ofHours(1), Duration.ofHours(1))) {
            catalog.refresh();
            clock.advance(expected.minusMinutes(1));
            assertThat(catalog.refreshDue()).as("antes de %s", expected).isFalse();
            clock.advance(Duration.ofMinutes(1));
            assertThat(catalog.refreshDue()).as("depois de %s", expected).isTrue();
        }
    }

    @Test
    void aCleanRoundResetsTheWaitAfterFailures() {
        when(endOfLife.releaseCycles(anyString())).thenThrow(timeout());
        catalog.refresh();
        clock.advance(Duration.ofMinutes(5));
        catalog.refresh();

        reset(endOfLife);
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        clock.advance(Duration.ofMinutes(10));
        catalog.refresh();
        when(endOfLife.releaseCycles("go")).thenThrow(timeout());
        clock.advance(Duration.ofHours(1));
        catalog.refresh();

        clock.advance(Duration.ofMinutes(5));
        assertThat(catalog.refreshDue()).isTrue();
    }

    @Test
    void aFewSecondsOfClockDriftDoNotPushTheRoundToTheNextWakeUp() {
        when(endOfLife.releaseCycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();

        clock.advance(Duration.ofMinutes(60).minusSeconds(10));
        assertThat(catalog.refreshDue()).isTrue();
    }

    @Test
    void theRetryIntervalMustBePositiveAndNoLongerThanTheRefreshInterval() {
        assertThatThrownBy(() -> new ReleaseProperties(true, Duration.ofHours(1), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ReleaseProperties(true, Duration.ofHours(1), Duration.ofHours(2)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ReleaseProperties(true, Duration.ofHours(1), null).retryInterval())
                .isEqualTo(Duration.ofMinutes(5));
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
