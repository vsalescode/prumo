package dev.prumo.release;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import dev.prumo.release.CurrentReleases.Cycle;
import dev.prumo.release.CurrentReleases.ProductReleases;

@WebMvcTest(ReleaseController.class)
class ReleaseControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ReleaseCatalog catalog;

    @Test
    void returnsThePanelWithPublicCache() throws Exception {
        when(catalog.current()).thenReturn(new CurrentReleases(Instant.parse("2026-12-23T10:00:00Z"), true, List.of(),
                List.of(new ProductReleases(TrackedProduct.JAVA, "Java (Eclipse Temurin)",
                        TrackedProduct.Category.LANGUAGE, true,
                        new Cycle("25", "25.0.1+8", LocalDate.of(2026, 10, 21), LocalDate.of(2025, 9, 16), true,
                                LocalDate.of(2031, 9, 30)),
                        new Cycle("27", "27.0.1.1+4", null, LocalDate.of(2026, 9, 15), false,
                                LocalDate.of(2027, 3, 9)),
                        "8", "https://endoflife.date/eclipse-temurin"))));

        mvc.perform(get("/api/v1/releases"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=1800, public"))
                .andExpect(jsonPath("$.products[0].product").value("JAVA"))
                .andExpect(jsonPath("$.products[0].category").value("LANGUAGE"))
                .andExpect(jsonPath("$.products[0].recommended.cycle").value("25"))
                .andExpect(jsonPath("$.products[0].recommended.eolDate").value("2031-09-30"))
                .andExpect(jsonPath("$.products[0].newest.cycle").value("27"))
                .andExpect(jsonPath("$.products[0].oldestSupported").value("8"));
    }

    @Test
    void anIncompletePanelIsCachedForOnlyAMinute() throws Exception {
        when(catalog.current()).thenReturn(new CurrentReleases(Instant.parse("2026-12-23T10:00:00Z"), false,
                List.of("Não deu para carregar Go agora."), List.of()));

        mvc.perform(get("/api/v1/releases"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"))
                .andExpect(jsonPath("$.complete").value(false));
    }

    @Test
    void panelNotLoadedYetIsServiceUnavailableWithRetryAfter() throws Exception {
        when(catalog.current())
                .thenThrow(new ReleasesUnavailableException("As versões ainda estão sendo carregadas."));

        mvc.perform(get("/api/v1/releases"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.title").value("Versões indisponíveis"));
    }
}
