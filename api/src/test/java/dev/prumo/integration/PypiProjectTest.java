package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;

/** Projeto do PyPI lido numa passada só, a partir de uma resposta real. */
class PypiProjectTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final PypiClient pypi = new PypiClient(builder, TestIntegrations.properties(), TestIntegrations.caller());

    @Test
    void realResponse() {
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/six/json")).andRespond(
                withSuccess(Fixtures.read("external/pypi-six.json"), MediaType.APPLICATION_JSON));

        PypiProject project = pypi.project("six").orElseThrow();

        assertThat(project.latestVersion()).isEqualTo("1.17.0");
        assertThat(project.history()).isEqualTo(new PackageHistory(Instant.parse("2010-06-29T19:56:36.719942Z"), 29));
        assertThat(project.deprecation()).isNull();
        // Só declara "Homepage", que aponta para o GitHub.
        assertThat(project.repository()).isEqualTo("https://github.com/benjaminp/six");
    }

    @Test
    void prefersTheSourceLinkAndReadsInfoAfterReleases() {
        String body = "{\"releases\":{\"1.0\":[{\"upload_time_iso_8601\":\"2020-01-01T00:00:00Z\"}]},"
                + "\"info\":{\"version\":\"1.0\",\"yanked\":false,\"home_page\":null,\"project_urls\":{"
                + "\"Documentation\":\"https://docs.example.org\",\"Homepage\":\"https://gitlab.com/o/r\","
                + "\"Source Code\":\"https://github.com/o/r\"}}}";
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/x/json")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        PypiProject project = pypi.project("x").orElseThrow();

        assertThat(project.repository()).isEqualTo("https://github.com/o/r");
        assertThat(project.history().versions()).isOne();
    }

    @Test
    void skipsFundingAndIssueLinksWhenThereIsNoSourceLabel() {
        String body = "{\"info\":{\"version\":\"1\",\"project_urls\":{\"Homepage\":\"https://ex.org\","
                + "\"Funding\":\"https://github.com/sponsors/o\",\"Issues\":\"https://github.com/o/r/issues\","
                + "\"Repo\":\"https://github.com/o/r\"}},\"releases\":{}}";
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/f/json")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThat(pypi.project("f")).hasValueSatisfying(p -> assertThat(p.repository()).isEqualTo("https://github.com/o/r"));
    }

    @Test
    void onlyCodeHostLinkThatIsNotSourceIsSkipped() {
        String body = "{\"info\":{\"version\":\"1\",\"project_urls\":{\"Funding\":\"https://github.com/sponsors/o\","
                + "\"Homepage\":\"https://gitlab.com/o/r\"}},\"releases\":{}}";
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/g/json")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThat(pypi.project("g")).hasValueSatisfying(p -> assertThat(p.repository()).isEqualTo("https://gitlab.com/o/r"));
    }

    @Test
    void yankedVersionComesBeforeTheInactiveMark() {
        String body = "{\"info\":{\"version\":\"2.0\",\"yanked\":true,\"yanked_reason\":\"quebra a instalação\","
                + "\"classifiers\":[\"" + PypiProject.INACTIVE + "\"],\"project_urls\":{\"Docs\":\"http://x.org\"}},"
                + "\"releases\":{}}";
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/y/json")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        PypiProject project = pypi.project("y").orElseThrow();

        assertThat(project.deprecation()).isEqualTo("quebra a instalação");
        assertThat(project.repository()).isNull();
        assertThat(project.history()).isEqualTo(new PackageHistory(null, 0));
    }

    @Test
    void inactiveClassifierMarksTheProject() {
        String body = "{\"info\":{\"version\":\"1\",\"classifiers\":[\"" + PypiProject.INACTIVE + "\"]},\"releases\":{}}";
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/z/json")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThat(pypi.project("z")).hasValueSatisfying(p -> assertThat(p.deprecation()).isEqualTo(PypiProject.INACTIVE));
    }

    @Test
    void missingProjectIsEmptyAndAnOddDocumentIsAFailure() {
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/nao-existe/json")).andRespond(withResourceNotFound());
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/estranho/json"))
                .andRespond(withSuccess("{\"releases\":{}}", MediaType.APPLICATION_JSON));

        assertThat(pypi.project("nao-existe")).isEmpty();
        assertThatThrownBy(() -> pypi.project("estranho")).isInstanceOf(ExternalServiceException.class);
    }
}
