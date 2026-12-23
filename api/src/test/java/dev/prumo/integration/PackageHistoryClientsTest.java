package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;

/** Histórico de pacote no npm e no PyPI, lido em streaming a partir de respostas reais. */
class PackageHistoryClientsTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final NpmRegistryClient npm =
            new NpmRegistryClient(builder, TestIntegrations.properties(), TestIntegrations.caller());
    private final PypiClient pypi = new PypiClient(builder, TestIntegrations.properties(), TestIntegrations.caller());

    @Test
    void npmCountsVersionsAndReadsCreationDate() {
        server.expect(requestTo(TestIntegrations.NPM + "/chalk")).andRespond(
                withSuccess(Fixtures.read("external/npm-chalk.json"), MediaType.APPLICATION_JSON));

        PackageHistory history = npm.history("chalk").orElseThrow();

        assertThat(history.firstPublished()).isEqualTo(Instant.parse("2013-08-03T00:21:56.318Z"));
        assertThat(history.versions()).isEqualTo(6);
    }

    @Test
    void npmKeepsTheHistoryOfAPackageReplacedByAStub() {
        server.expect(requestTo(TestIntegrations.NPM + "/termtint")).andRespond(
                withSuccess(Fixtures.read("external/npm-termtint.json"), MediaType.APPLICATION_JSON));

        PackageHistory history = npm.history("termtint").orElseThrow();

        assertThat(history.firstPublished()).isEqualTo(Instant.parse("2026-12-18T05:23:01.557Z"));
        assertThat(history.versions()).isEqualTo(4);
    }

    @Test
    void npmEncodesTheSlashOfScopedPackages() {
        server.expect(requestTo(TestIntegrations.NPM + "/@okkishops%2Faireach-cli"))
                .andRespond(withSuccess("{\"name\":\"x\",\"time\":{\"created\":\"2026-12-01T00:00:00Z\",\"1.0.0\":\"2026-12-01T00:00:00Z\"}}",
                        MediaType.APPLICATION_JSON));

        assertThat(npm.history("@okkishops/aireach-cli")).hasValueSatisfying(h -> assertThat(h.versions()).isOne());
        server.verify();
    }

    @Test
    void npmSkipsBigFieldsBeforeTime() {
        String body = "{\"versions\":{\"1.0.0\":{\"dependencies\":{\"a\":\"1\"},\"scripts\":[1,2,{\"x\":null}]}},"
                + "\"readme\":\"" + "x".repeat(10_000) + "\",\"time\":{\"created\":\"2020-01-01T00:00:00Z\","
                + "\"modified\":\"2026-01-01T00:00:00Z\",\"1.0.0\":\"2020-01-01T00:00:00Z\",\"2.0.0\":\"2021-01-01T00:00:00Z\"}}";
        server.expect(requestTo(TestIntegrations.NPM + "/big")).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThat(npm.history("big")).contains(new PackageHistory(Instant.parse("2020-01-01T00:00:00Z"), 2));
    }

    @Test
    void pypiTakesTheOldestUploadAcrossReleases() {
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/pymilvus/json")).andRespond(
                withSuccess(Fixtures.read("external/pypi-pymilvus.json"), MediaType.APPLICATION_JSON));

        PackageHistory history = pypi.history("pymilvus").orElseThrow();

        assertThat(history.firstPublished()).isEqualTo(Instant.parse("2019-06-16T07:50:40.087675Z"));
        assertThat(history.versions()).isEqualTo(5);
    }

    @Test
    void pypiCountsReleasesWithoutFiles() {
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/x/json")).andRespond(withSuccess(
                "{\"info\":{\"name\":\"x\"},\"releases\":{\"0.1\":[],\"0.2\":[{\"upload_time_iso_8601\":\"2024-01-01T00:00:00Z\"}]}}",
                MediaType.APPLICATION_JSON));

        assertThat(pypi.history("x")).contains(new PackageHistory(Instant.parse("2024-01-01T00:00:00Z"), 2));
    }

    @Test
    void deletedPackageIsEmpty() {
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/wsebetvsex/json")).andRespond(withResourceNotFound());
        server.expect(requestTo(TestIntegrations.NPM + "/sumiu")).andRespond(withResourceNotFound());

        assertThat(pypi.history("wsebetvsex")).isEmpty();
        assertThat(npm.history("sumiu")).isEmpty();
    }

    @Test
    void serverErrorIsRetriedOnceAndThenFails() {
        server.expect(times(2), requestTo(TestIntegrations.PYPI + "/pypi/x/json")).andRespond(withServerError());

        assertThatThrownBy(() -> pypi.history("x"))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageStartingWith("PyPI:");
        server.verify();
    }

    @Test
    void unexpectedDocumentIsAFailureNotAMissingPackage() {
        server.expect(requestTo(TestIntegrations.NPM + "/sem-time"))
                .andRespond(withSuccess("{\"name\":\"sem-time\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/html/json"))
                .andRespond(withSuccess("<html>manutenção</html>", MediaType.TEXT_HTML));

        assertThatThrownBy(() -> npm.history("sem-time")).isInstanceOf(ExternalServiceException.class);
        assertThatThrownBy(() -> pypi.history("html")).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void redirectIsAFailureNotAMissingPackage() {
        server.expect(requestTo(TestIntegrations.PYPI + "/pypi/Nome_X/json"))
                .andRespond(withStatus(HttpStatus.MOVED_PERMANENTLY));

        assertThatThrownBy(() -> pypi.history("Nome_X")).isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void historyFailuresDoNotOpenTheCircuitUsedByTheAnalysis() {
        ResilientCaller caller = TestIntegrations.caller();
        NpmRegistryClient client = new NpmRegistryClient(builder, TestIntegrations.properties(), caller);
        server.expect(times(40), requestTo(TestIntegrations.NPM + "/x")).andRespond(withServerError());

        for (int i = 0; i < 20; i++) {
            assertThatThrownBy(() -> client.history("x")).isInstanceOf(ExternalServiceException.class);
        }

        assertThat(caller.state(ExternalService.NPM_HISTORY)).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(caller.state(ExternalService.NPM_REGISTRY)).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void checkHistoryFailuresDoNotOpenTheCircuitOfTheAlertTabs() {
        ResilientCaller caller = TestIntegrations.caller();
        NpmRegistryClient client = new NpmRegistryClient(builder, TestIntegrations.properties(), caller);
        server.expect(times(40), requestTo(TestIntegrations.NPM + "/x")).andRespond(withServerError());

        for (int i = 0; i < 20; i++) {
            assertThatThrownBy(() -> client.checkHistory("x")).isInstanceOf(ExternalServiceException.class);
        }

        assertThat(caller.state(ExternalService.NPM_CHECK)).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(caller.state(ExternalService.NPM_HISTORY)).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void checkHistoryReadsTheSameDocument() {
        server.expect(requestTo(TestIntegrations.NPM + "/termtint")).andRespond(
                withSuccess(Fixtures.read("external/npm-termtint.json"), MediaType.APPLICATION_JSON));

        assertThat(npm.checkHistory("termtint")).contains(
                new PackageHistory(Instant.parse("2026-12-18T05:23:01.557Z"), 4));
    }

    @Test
    void invalidNamesAreNotRequested() {
        assertThat(pypi.history("../etc/passwd")).isEmpty();
        assertThat(pypi.history("a b")).isEmpty();
        assertThat(npm.history("../../x")).isEmpty();
        server.verify();
    }
}
