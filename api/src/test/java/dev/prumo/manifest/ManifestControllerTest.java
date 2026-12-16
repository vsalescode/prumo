package dev.prumo.manifest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(ManifestController.class)
@Import({ManifestService.class, PomXmlParser.class, PackageJsonParser.class})
@TestPropertySource(properties = "prumo.manifest.max-length=500")
class ManifestControllerTest {

    @TestConfiguration
    @EnableConfigurationProperties(ManifestProperties.class)
    static class Config {
    }

    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    private MockMvc mvc;

    @Test
    void parsesPom() throws Exception {
        String pom = "<project><dependencies><dependency><groupId>a</groupId>"
                + "<artifactId>b</artifactId><version>1.0</version></dependency></dependencies></project>";

        mvc.perform(post("/api/v1/manifests/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("MAVEN", pom)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("MAVEN"))
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.dependencies[0].group").value("a"))
                .andExpect(jsonPath("$.dependencies[0].name").value("b"))
                .andExpect(jsonPath("$.dependencies[0].version").value("1.0"))
                .andExpect(jsonPath("$.dependencies[0].status").value("DECLARED"));
    }

    @Test
    void parsesPackageJson() throws Exception {
        mvc.perform(post("/api/v1/manifests/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("NPM", "{\"dependencies\":{\"react\":\"^19.0.0\"}}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.dependencies[0].scope").value("runtime"));
    }

    @Test
    void malformedManifestReturnsProblemDetail() throws Exception {
        mvc.perform(post("/api/v1/manifests/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("MAVEN", "<project>")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Manifesto inválido"));
    }

    @Test
    void manifestOverTheLimitIsRejected() throws Exception {
        mvc.perform(post("/api/v1/manifests/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("NPM", "{\"x\":\"" + "a".repeat(600) + "\"}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("O manifesto passa do limite de 500 caracteres."));
    }

    @Test
    void missingFieldsAreRejected() throws Exception {
        mvc.perform(post("/api/v1/manifests/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unknownEcosystemIsRejected() throws Exception {
        mvc.perform(post("/api/v1/manifests/parse")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("GRADLE", "x")))
                .andExpect(status().isBadRequest());
    }

    private String body(String type, String content) {
        return json.writeValueAsString(Map.of("type", type, "content", content));
    }
}
