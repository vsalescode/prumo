package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;

/** Downloads da última semana no npm, a partir de uma resposta real. */
class NpmDownloadsClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final NpmDownloadsClient downloads =
            new NpmDownloadsClient(builder, TestIntegrations.properties(), TestIntegrations.caller());

    @Test
    void weeklyDownloads() {
        server.expect(requestTo(TestIntegrations.NPM_DOWNLOADS + "/downloads/point/last-week/react")).andRespond(
                withSuccess(Fixtures.read("external/npm-downloads-react.json"), MediaType.APPLICATION_JSON));

        assertThat(downloads.lastWeek("react")).contains(298_318_649L);
    }

    @Test
    void keepsTheScopeSlash() {
        server.expect(requestTo(TestIntegrations.NPM_DOWNLOADS + "/downloads/point/last-week/@types/node"))
                .andRespond(withSuccess("{\"downloads\":735552168,\"package\":\"@types/node\"}", MediaType.APPLICATION_JSON));

        assertThat(downloads.lastWeek("@types/node")).contains(735_552_168L);
        server.verify();
    }

    @Test
    void missingPackageIsEmpty() {
        server.expect(requestTo(TestIntegrations.NPM_DOWNLOADS + "/downloads/point/last-week/nao-existe"))
                .andRespond(withResourceNotFound());

        assertThat(downloads.lastWeek("nao-existe")).isEmpty();
    }

    @Test
    void answerWithoutTheCountIsAFailure() {
        server.expect(requestTo(TestIntegrations.NPM_DOWNLOADS + "/downloads/point/last-week/x"))
                .andRespond(withSuccess("{\"error\":\"x\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> downloads.lastWeek("x")).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void serviceFailureIsNotMissing() {
        server.expect(times(2), requestTo(TestIntegrations.NPM_DOWNLOADS + "/downloads/point/last-week/x"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> downloads.lastWeek("x")).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void invalidNameIsEmptyWithoutCalling() {
        assertThat(downloads.lastWeek("../../x")).isEmpty();
        server.verify();
    }
}
