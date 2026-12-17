package dev.prumo.analysis;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import dev.prumo.analysis.AnalysisReport.DependencyReport;
import dev.prumo.analysis.AnalysisReport.SupportReport;
import dev.prumo.analysis.AnalysisReport.VulnerabilityReport;
import dev.prumo.integration.Severity;
import dev.prumo.manifest.Dependency.VersionStatus;
import dev.prumo.manifest.Ecosystem;
import dev.prumo.manifest.InvalidManifestException;
import dev.prumo.version.UpdateType;

@WebMvcTest(AnalysisController.class)
class AnalysisControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AnalysisService service;

    @Test
    void returnsTheReport() throws Exception {
        DependencyReport log4j = new DependencyReport("org.apache.logging.log4j:log4j-core", "compile", "2.14.1",
                VersionStatus.DECLARED, "2.14.1", "2.25.0", UpdateType.MINOR,
                List.of(new VulnerabilityReport("GHSA-jfh8-c2jp-5v3q", "Remote code injection in Log4j",
                        Severity.CRITICAL, List.of("CVE-2021-44228"), "2.15.0", false,
                        "https://osv.dev/vulnerability/GHSA-jfh8-c2jp-5v3q")),
                new SupportReport("log4j", "2", LocalDate.of(2099, 1, 1), false, "2.25.0"), 30);
        when(service.analyze(any(), anyString())).thenReturn(new AnalysisReport(UUID.randomUUID(), Ecosystem.MAVEN,
                Instant.parse("2026-12-16T12:00:00Z"), 30, "F", true,
                new AnalysisReport.Summary(1, 0, 1, 1, 0, 0), List.of(log4j), List.of()));

        mvc.perform(post("/api/v1/analyses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MAVEN\",\"content\":\"<project/>\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grade").value("F"))
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.summary.vulnerable").value(1))
                .andExpect(jsonPath("$.dependencies[0].update").value("MINOR"))
                .andExpect(jsonPath("$.dependencies[0].vulnerabilities[0].severity").value("CRITICAL"))
                .andExpect(jsonPath("$.dependencies[0].vulnerabilities[0].fixedIn").value("2.15.0"))
                .andExpect(jsonPath("$.dependencies[0].support.eolDate").value("2099-01-01"));
    }

    @Test
    void invalidManifestReturnsProblemDetail() throws Exception {
        when(service.analyze(any(), anyString())).thenThrow(new InvalidManifestException("O pom.xml está vazio."));

        mvc.perform(post("/api/v1/analyses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"MAVEN\",\"content\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("O pom.xml está vazio."));
    }

    @Test
    void missingTypeIsRejected() throws Exception {
        mvc.perform(post("/api/v1/analyses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }
}
