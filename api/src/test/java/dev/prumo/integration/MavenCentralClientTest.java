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
import dev.prumo.version.MavenVersions;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;

class MavenCentralClientTest {

    private static final String GUAVA = TestIntegrations.MAVEN + "/com/google/guava/guava/maven-metadata.xml";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final MavenCentralClient client =
            new MavenCentralClient(builder, TestIntegrations.properties(), TestIntegrations.caller());

    @Test
    void readsPublishedVersionsFromRealMetadata() {
        server.expect(requestTo(GUAVA)).andRespond(
                withSuccess(Fixtures.read("external/maven-metadata-guava.xml"), MediaType.APPLICATION_XML));

        List<String> versions = client.versions("com.google.guava", "guava").orElseThrow();

        assertThat(versions).contains("33.0.0-jre", "33.8.0-jre", "33.8.0-android");
        assertThat(MavenVersions.latestStable("33.0.0-jre", versions)).contains("33.8.0-jre");
        server.verify();
    }

    @Test
    void unknownArtifactIsEmpty() {
        server.expect(requestTo(TestIntegrations.MAVEN + "/org/acme/nope/maven-metadata.xml"))
                .andRespond(withResourceNotFound());

        assertThat(client.versions("org.acme", "nope")).isEmpty();
    }

    @Test
    void serverErrorIsRetriedOnceAndThenReported() {
        server.expect(times(2), requestTo(GUAVA)).andRespond(withServerError());

        assertThatThrownBy(() -> client.versions("com.google.guava", "guava"))
                .isInstanceOf(ExternalServiceException.class)
                .extracting(e -> ((ExternalServiceException) e).service())
                .isEqualTo(ExternalService.MAVEN_CENTRAL);
        server.verify();
    }

    @Test
    void coordinatesThatCouldEscapeThePathAreNotRequested() {
        assertThat(client.versions("..", "x")).isEmpty();
        assertThat(client.versions("org.acme", "a/b")).isEmpty();
        assertThat(client.versions(null, "x")).isEmpty();
        server.verify(); // nenhuma requisição esperada
    }

    @Test
    void historyCountsTheVersionsWithoutDates() {
        server.expect(requestTo(GUAVA)).andRespond(
                withSuccess(Fixtures.read("external/maven-metadata-guava.xml"), MediaType.APPLICATION_XML));

        PackageHistory history = client.history("com.google.guava", "guava").orElseThrow();

        assertThat(history.firstPublished()).isNull();
        assertThat(history.versions()).isGreaterThan(3);
    }

    @Test
    void historyFailuresDoNotOpenTheCircuitUsedByTheAnalysis() {
        ResilientCaller caller = TestIntegrations.caller();
        MavenCentralClient isolated = new MavenCentralClient(builder, TestIntegrations.properties(), caller);
        server.expect(times(40), requestTo(GUAVA)).andRespond(withServerError());

        for (int i = 0; i < 20; i++) {
            assertThatThrownBy(() -> isolated.history("com.google.guava", "guava"))
                    .isInstanceOf(ExternalServiceException.class);
        }

        assertThat(caller.state(ExternalService.MAVEN_HISTORY)).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(caller.state(ExternalService.MAVEN_CENTRAL)).isEqualTo(CircuitBreaker.State.CLOSED);
    }
}
