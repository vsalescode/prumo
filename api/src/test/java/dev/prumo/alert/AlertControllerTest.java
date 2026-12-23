package dev.prumo.alert;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import dev.prumo.alert.CompromisedReport.CompromisedPackage;
import dev.prumo.alert.CompromisedReport.Kind;
import dev.prumo.integration.Severity;

@WebMvcTest(AlertController.class)
class AlertControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AlertFeeds feeds;

    @Test
    void returnsCompromisedPackagesWithShortPublicCache() throws Exception {
        when(feeds.compromised(AlertEcosystem.PYPI)).thenReturn(new CompromisedReport(AlertEcosystem.PYPI,
                Instant.parse("2026-12-23T10:00:00Z"), true, List.of(), List.of(new CompromisedPackage(
                        "GHSA-3qrm-jmpj-x547", "pymilvus", List.of("= 3.0.6"), Kind.HIJACKED,
                        "Malicious code in pymilvus (PyPI)", "An injected block runs on import.",
                        Instant.parse("2026-12-22T12:30:47Z"), "https://github.com/advisories/GHSA-3qrm-jmpj-x547",
                        Instant.parse("2019-06-16T07:50:40Z"), 154))));

        mvc.perform(get("/api/v1/alerts/compromised").param("ecosystem", "PYPI"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=300, public"))
                .andExpect(jsonPath("$.ecosystem").value("PYPI"))
                .andExpect(jsonPath("$.packages[0].kind").value("HIJACKED"))
                .andExpect(jsonPath("$.packages[0].affectedRanges[0]").value("= 3.0.6"))
                .andExpect(jsonPath("$.packages[0].versionCount").value(154));
    }

    @Test
    void returnsVulnerabilities() throws Exception {
        when(feeds.vulnerabilities(AlertEcosystem.MAVEN)).thenReturn(new VulnerabilitiesReport(AlertEcosystem.MAVEN,
                Instant.parse("2026-12-23T10:00:00Z"), true, List.of(), List.of(
                        new VulnerabilitiesReport.RecentVulnerability("GHSA-q57w-g8rw-8595", "CVE-2026-86600",
                                "Snowflake drivers", Severity.HIGH, 8.2, Instant.parse("2026-12-22T19:45:53Z"), "u",
                                List.of(new VulnerabilitiesReport.AffectedPackage("net.snowflake:snowflake-jdbc",
                                        ">= 3.24.0, < 4.3.4", "4.3.4"))))));

        mvc.perform(get("/api/v1/alerts/vulnerabilities").param("ecosystem", "MAVEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vulnerabilities[0].severity").value("HIGH"))
                .andExpect(jsonPath("$.vulnerabilities[0].packages[0].fixedIn").value("4.3.4"));
    }

    @Test
    void unknownEcosystemIsBadRequest() throws Exception {
        mvc.perform(get("/api/v1/alerts/compromised").param("ecosystem", "RUBYGEMS"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/alerts/compromised"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tabNotLoadedYetIsServiceUnavailableWithRetryAfter() throws Exception {
        when(feeds.vulnerabilities(AlertEcosystem.NPM))
                .thenThrow(new AlertsUnavailableException("Os alertas ainda estão sendo carregados."));

        mvc.perform(get("/api/v1/alerts/vulnerabilities").param("ecosystem", "NPM"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.title").value("Alertas indisponíveis"))
                .andExpect(jsonPath("$.detail").value("Os alertas ainda estão sendo carregados."));
    }
}
