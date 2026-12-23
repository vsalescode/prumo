package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Manifesto da última versão no npm, a partir de respostas reais, e o link do repositório. */
class NpmManifestTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final NpmRegistryClient npm =
            new NpmRegistryClient(builder, TestIntegrations.properties(), TestIntegrations.caller());

    private static JsonNode json(String text) {
        return JsonMapper.builder().build().readTree(text);
    }

    @Test
    void deprecatedPackage() {
        server.expect(requestTo(TestIntegrations.NPM + "/request/latest")).andRespond(
                withSuccess(Fixtures.read("external/npm-request-latest.json"), MediaType.APPLICATION_JSON));

        NpmManifest manifest = npm.latestManifest("request").orElseThrow();

        assertThat(manifest.version()).isEqualTo("2.88.2");
        assertThat(manifest.deprecation()).startsWith("request has been deprecated");
        // Tem scripts de teste e lint, mas nenhum que rode na instalação.
        assertThat(manifest.installScripts()).isEmpty();
        assertThat(manifest.repository()).isEqualTo("https://github.com/request/request");
    }

    @Test
    void packageWithAPostinstallScript() {
        server.expect(requestTo(TestIntegrations.NPM + "/esbuild/latest")).andRespond(
                withSuccess(Fixtures.read("external/npm-esbuild-latest.json"), MediaType.APPLICATION_JSON));

        NpmManifest manifest = npm.latestManifest("esbuild").orElseThrow();

        assertThat(manifest.deprecation()).isNull();
        assertThat(manifest.installScripts()).containsExactly("postinstall");
        assertThat(manifest.repository()).isEqualTo("https://github.com/evanw/esbuild");
    }

    @Test
    void missingPackageIsEmpty() {
        server.expect(requestTo(TestIntegrations.NPM + "/@inventado%2Fpacote/latest")).andRespond(withResourceNotFound());

        assertThat(npm.latestManifest("@inventado/pacote")).isEmpty();
        server.verify();
    }

    @Test
    void invalidNameIsEmptyWithoutCalling() {
        assertThat(npm.latestManifest("a b")).isEmpty();
        server.verify();
    }

    @Test
    void gypfileCountsAsAnInstallScriptOnlyWithoutInstallOrPreinstall() {
        NpmManifest withPostinstall = NpmRegistryClient.manifest(json(
                "{\"version\":\"1.0.0\",\"gypfile\":true,\"scripts\":{\"postinstall\":\"x\",\"test\":\"y\"},"
                        + "\"deprecated\":\"\",\"repository\":\"user/repo\"}"));
        NpmManifest withPreinstall = NpmRegistryClient.manifest(json(
                "{\"version\":\"1.0.0\",\"gypfile\":true,\"scripts\":{\"preinstall\":\"x\"}}"));

        // O npm roda "node-gyp rebuild" antes do postinstall, mas não quando já há preinstall ou install.
        assertThat(withPostinstall.installScripts()).containsExactly("install", "postinstall");
        assertThat(withPreinstall.installScripts()).containsExactly("preinstall");
        // "deprecated" vazio não é descontinuado.
        assertThat(withPostinstall.deprecation()).isNull();
        assertThat(withPostinstall.repository()).isEqualTo("https://github.com/user/repo");
    }

    @Test
    void deprecatedTrueWithoutMessage() {
        NpmManifest manifest = NpmRegistryClient.manifest(json("{\"version\":\"1.0.0\",\"deprecated\":true}"));

        assertThat(manifest.deprecation()).isEqualTo(NpmRegistryClient.DEPRECATED_WITHOUT_MESSAGE);
    }

    @Test
    void registryFailureIsNotMissing() {
        server.expect(times(2), requestTo(TestIntegrations.NPM + "/x/latest")).andRespond(withServerError());

        assertThatThrownBy(() -> npm.latestManifest("x")).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void manifestWithoutVersionIsAFailure() {
        assertThatThrownBy(() -> NpmRegistryClient.manifest(json("{\"error\":\"x\"}")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void repositoryUrlForms() {
        List<String> inputs = List.of("git+https://github.com/a/b.git", "git://github.com/a/b.git",
                "git@github.com:a/b.git", "ssh://git@github.com/a/b.git", "github:a/b", "a/b", "gitlab:a/b",
                "git+ssh://git@github.com:a/b.git", "GIT+HTTPS://github.com/a/b.git", "http://github.com/a/b");
        assertThat(inputs).map(RepositoryUrl::normalize).containsOnly("https://github.com/a/b", "https://gitlab.com/a/b");
        assertThat(RepositoryUrl.normalize("gitlab:a/b")).isEqualTo("https://gitlab.com/a/b");
        // O .git sai também antes de um fragmento.
        assertThat(RepositoryUrl.normalize("git+https://github.com/a/b.git#v1.0")).isEqualTo("https://github.com/a/b#v1.0");
    }

    @Test
    void repositoryUrlRefusesWhatIsNotAnHttpsLink() {
        // http só vira https nos hosts de código conhecidos.
        assertThat(RepositoryUrl.normalize("http://example.org/a/b")).isNull();
        assertThat(RepositoryUrl.normalize("javascript:alert(1)")).isNull();
        assertThat(RepositoryUrl.normalize("https://user:senha@github.com/a/b")).isNull();
        assertThat(RepositoryUrl.normalize("file:///etc/passwd")).isNull();
        assertThat(RepositoryUrl.normalize("  ")).isNull();
        assertThat(RepositoryUrl.normalize(null)).isNull();
    }
}
