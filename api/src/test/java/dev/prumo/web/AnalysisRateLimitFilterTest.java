package dev.prumo.web;

import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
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
        "prumo.rate-limit.analyses-per-window=2",
        "prumo.rate-limit.window=1m",
        "prumo.rate-limit.max-tracked-clients=100",
        "prumo.manifest.max-length=1000"})
class AnalysisRateLimitFilterTest {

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
    void blocksTheThirdAnalysisFromTheSameIpWithProblemDetail() throws Exception {
        mvc.perform(analysisFrom("10.0.0.1")).andExpect(status().isOk());
        mvc.perform(analysisFrom("10.0.0.1")).andExpect(status().isOk());

        mvc.perform(analysisFrom("10.0.0.1"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Muitas análises seguidas"))
                .andExpect(jsonPath("$.detail").value(startsWith("Limite de 2 análises a cada minuto. Tente de novo em ")))
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void eachIpHasItsOwnLimit() throws Exception {
        mvc.perform(analysisFrom("10.0.0.2")).andExpect(status().isOk());
        mvc.perform(analysisFrom("10.0.0.2")).andExpect(status().isOk());
        mvc.perform(analysisFrom("10.0.0.2")).andExpect(status().isTooManyRequests());

        mvc.perform(analysisFrom("10.0.0.3")).andExpect(status().isOk());
    }

    @Test
    void otherRoutesAreNotLimited() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/manifests/parse").with(ip("10.0.0.4"))
                            .contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isOk());
        }
        for (int i = 0; i < 3; i++) {
            mvc.perform(get("/api/v1/analyses").with(ip("10.0.0.4")))
                    .andExpect(status().isMethodNotAllowed());
        }
    }

    private static MockHttpServletRequestBuilder analysisFrom(String ip) {
        return post("/api/v1/analyses").with(ip(ip)).contentType(MediaType.APPLICATION_JSON).content(BODY);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor ip(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }
}
