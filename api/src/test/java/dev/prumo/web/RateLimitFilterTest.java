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
import dev.prumo.check.PackageCheckController;
import dev.prumo.check.PackageChecker;
import dev.prumo.manifest.ManifestController;
import dev.prumo.manifest.ManifestProperties;
import dev.prumo.manifest.ManifestService;
import dev.prumo.manifest.PackageJsonParser;
import dev.prumo.manifest.PomXmlParser;

@WebMvcTest({AnalysisController.class, ManifestController.class, PackageCheckController.class})
@Import({ManifestService.class, PomXmlParser.class, PackageJsonParser.class})
@TestPropertySource(properties = {
        "prumo.rate-limit.analyses-per-window=2",
        "prumo.rate-limit.checks-per-window=2",
        "prumo.rate-limit.window=1m",
        "prumo.rate-limit.max-tracked-clients=100",
        "prumo.manifest.max-length=1000"})
class RateLimitFilterTest {

    private static final String CHECK_BODY = "{\"ecosystem\":\"NPM\",\"names\":[\"chalk\"]}";
    private static final String BODY = "{\"type\":\"NPM\",\"content\":\"{}\"}";

    @TestConfiguration
    @EnableConfigurationProperties(ManifestProperties.class)
    static class Config {
    }

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AnalysisService service;

    @MockitoBean
    private PackageChecker checker;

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

    @Test
    void packageChecksHaveTheirOwnQuota() throws Exception {
        mvc.perform(analysisFrom("10.0.0.5")).andExpect(status().isOk());
        mvc.perform(analysisFrom("10.0.0.5")).andExpect(status().isOk());
        mvc.perform(analysisFrom("10.0.0.5")).andExpect(status().isTooManyRequests());

        // As análises esgotadas não gastam a cota das verificações, e vice-versa.
        mvc.perform(checkFrom("10.0.0.5")).andExpect(status().isOk());
        mvc.perform(checkFrom("10.0.0.5")).andExpect(status().isOk());
        mvc.perform(checkFrom("10.0.0.5"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.title").value("Muitas verificações seguidas"))
                .andExpect(jsonPath("$.detail").value(startsWith("Limite de 2 verificações a cada minuto.")));
        mvc.perform(checkFrom("10.0.0.6")).andExpect(status().isOk());
        mvc.perform(checkFrom("10.0.0.6")).andExpect(status().isOk());
        mvc.perform(checkFrom("10.0.0.6")).andExpect(status().isTooManyRequests());
        mvc.perform(analysisFrom("10.0.0.6")).andExpect(status().isOk());
    }

    @Test
    void pathParametersDoNotEscapeTheLimit() throws Exception {
        // O MVC tira o que vem depois de ';' antes de casar a rota; o filtro precisa olhar o mesmo caminho.
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/package-checks;x=" + i).with(ip("10.0.0.7"))
                            .contentType(MediaType.APPLICATION_JSON).content(CHECK_BODY))
                    .andExpect(status().isOk());
        }
        mvc.perform(post("/api/v1/package-checks;x=9").with(ip("10.0.0.7"))
                        .contentType(MediaType.APPLICATION_JSON).content(CHECK_BODY))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/api/v1/analyses;jsessionid=1").with(ip("10.0.0.8"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
        mvc.perform(analysisFrom("10.0.0.8")).andExpect(status().isOk());
        mvc.perform(analysisFrom("10.0.0.8")).andExpect(status().isTooManyRequests());
    }

    private static MockHttpServletRequestBuilder checkFrom(String ip) {
        return post("/api/v1/package-checks").with(ip(ip)).contentType(MediaType.APPLICATION_JSON)
                .content(CHECK_BODY);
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
