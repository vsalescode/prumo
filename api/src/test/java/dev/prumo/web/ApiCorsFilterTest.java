package dev.prumo.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import dev.prumo.analysis.AnalysisController;
import dev.prumo.analysis.AnalysisService;
import dev.prumo.manifest.ManifestController;
import dev.prumo.manifest.ManifestProperties;
import dev.prumo.manifest.ManifestService;
import dev.prumo.manifest.PackageJsonParser;
import dev.prumo.manifest.PomXmlParser;

@WebMvcTest({AnalysisController.class, ManifestController.class})
@Import({ManifestService.class, PomXmlParser.class, PackageJsonParser.class})
@TestPropertySource(properties = {
        "prumo.cors.allowed-origins=https://prumo.exemplo.dev",
        "prumo.rate-limit.analyses-per-window=1",
        "prumo.rate-limit.window=1m",
        "prumo.rate-limit.max-tracked-clients=100",
        "prumo.manifest.max-length=1000"})
class ApiCorsFilterTest {

    private static final String FRONT = "https://prumo.exemplo.dev";
    private static final String BODY = "{\"type\":\"NPM\",\"content\":\"{}\"}";

    @TestConfiguration
    @EnableConfigurationProperties(ManifestProperties.class)
    static class Config {
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AnalysisService service;

    @Test
    void answersThePreflightFromTheFront() throws Exception {
        mvc.perform(options("/api/v1/analyses")
                        .header(HttpHeaders.ORIGIN, FRONT)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT));
    }

    @Test
    void keepsCorsHeadersOnTheRateLimitResponseSoTheFrontCanReadRetryAfter() throws Exception {
        mvc.perform(analysisFromFront()).andExpect(status().isOk());

        mvc.perform(analysisFromFront())
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, FRONT))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.RETRY_AFTER));
    }

    @Test
    void rejectsOtherOrigins() throws Exception {
        mvc.perform(options("/api/v1/analyses")
                        .header(HttpHeaders.ORIGIN, "https://outro.exemplo.dev")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden());
    }

    private MockHttpServletRequestBuilder analysisFromFront() {
        return post("/api/v1/analyses")
                .header(HttpHeaders.ORIGIN, FRONT)
                .with(request -> {
                    request.setRemoteAddr("10.0.0.9");
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY);
    }
}
