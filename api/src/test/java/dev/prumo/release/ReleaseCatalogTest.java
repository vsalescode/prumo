package dev.prumo.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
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

import org.junit.jupiter.api.Test;

import dev.prumo.integration.EndOfLifeClient;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.ReleaseCycle;
import dev.prumo.release.CurrentReleases.ProductReleases;

class ReleaseCatalogTest {

    private static final Instant START = Instant.parse("2026-12-23T10:00:00Z");
    private static final List<ReleaseCycle> CYCLES = List.of(new ReleaseCycle("2", false, LocalDate.of(2030, 1, 1),
            "2.1.0", LocalDate.of(2025, 1, 1), false, null, null, null));

    private final EndOfLifeClient endOfLife = mock(EndOfLifeClient.class);
    private final MutableClock clock = new MutableClock(START);
    private final ReleaseCatalog catalog = new ReleaseCatalog(endOfLife,
            new ReleaseProperties(true, Duration.ofHours(1)), clock);

    @Test
    void beforeTheFirstRefreshThePanelIsLoading() {
        assertThatThrownBy(catalog::current)
                .isInstanceOf(ReleasesUnavailableException.class)
                .hasMessageContaining("sendo carregadas");
    }

    @Test
    void readsComeFromMemoryInTheOrderOfTheProductList() {
        when(endOfLife.cycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();

        for (int i = 0; i < 20; i++) {
            catalog.current();
        }

        CurrentReleases current = catalog.current();
        assertThat(current.complete()).isTrue();
        assertThat(current.updatedAt()).isEqualTo(START);
        assertThat(current.products()).extracting(ProductReleases::product).containsExactly(TrackedProduct.values());
        // Uma consulta por produto na atualização; as leituras não chamam o endoflife.date.
        verify(endOfLife, times(TrackedProduct.values().length)).cycles(anyString());
    }

    @Test
    void aProductThatFailsIsLeftOutAndNamedInTheWarning() {
        when(endOfLife.cycles(anyString())).thenReturn(Optional.of(CYCLES));
        when(endOfLife.cycles("go")).thenThrow(new ExternalServiceException(ExternalService.END_OF_LIFE, "timeout", null));
        when(endOfLife.cycles("php")).thenReturn(Optional.empty());

        catalog.refresh();

        CurrentReleases current = catalog.current();
        assertThat(current.complete()).isFalse();
        assertThat(current.products()).extracting(ProductReleases::product)
                .doesNotContain(TrackedProduct.GO, TrackedProduct.PHP);
        assertThat(current.warnings()).singleElement().asString().contains("Go", "PHP");
    }

    @Test
    void whenEverythingFailsThePanelSaysTheSourceDidNotAnswer() {
        when(endOfLife.cycles(anyString()))
                .thenThrow(new ExternalServiceException(ExternalService.END_OF_LIFE, "timeout", null));

        catalog.refresh();

        assertThatThrownBy(catalog::current)
                .isInstanceOf(ReleasesUnavailableException.class)
                .hasMessageContaining("endoflife.date");
    }

    @Test
    void aFailedRefreshKeepsThePreviousCopyAndWarnsWhenItGetsOld() {
        when(endOfLife.cycles(anyString())).thenReturn(Optional.of(CYCLES));
        catalog.refresh();
        when(endOfLife.cycles(anyString()))
                .thenThrow(new ExternalServiceException(ExternalService.END_OF_LIFE, "timeout", null));

        clock.advance(Duration.ofHours(3));
        catalog.refresh();

        CurrentReleases current = catalog.current();
        assertThat(current.products()).hasSize(TrackedProduct.values().length);
        assertThat(current.complete()).isFalse();
        assertThat(current.warnings()).singleElement().asString().contains("3 horas");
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
