package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;

class NpmRegistryClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final NpmRegistryClient client =
            new NpmRegistryClient(builder, TestIntegrations.properties(), TestIntegrations.caller());

    @Test
    void readsLatestVersionFromRealResponse() {
        server.expect(requestTo(TestIntegrations.NPM + "/react/latest")).andRespond(
                withSuccess(Fixtures.read("external/npm-react-latest.json"), MediaType.APPLICATION_JSON));

        assertThat(client.latestVersion("react")).contains("19.3.1");
    }

    @Test
    void encodesTheSlashOfPackagesWithGroup() {
        server.expect(requestTo(TestIntegrations.NPM + "/@types%2Fnode/latest"))
                .andRespond(withSuccess("{\"version\":\"26.6.12\"}", MediaType.APPLICATION_JSON));

        assertThat(client.latestVersion("@types/node")).contains("26.6.12");
        server.verify();
    }

    @Test
    void unknownPackageIsEmpty() {
        server.expect(requestTo(TestIntegrations.NPM + "/nao-existe-xyz/latest")).andRespond(withResourceNotFound());

        assertThat(client.latestVersion("nao-existe-xyz")).isEmpty();
    }

    @Test
    void invalidNamesAreNotRequested() {
        assertThat(client.latestVersion("../../etc")).isEmpty();
        assertThat(client.latestVersion("a b")).isEmpty();
        server.verify();
    }
}
