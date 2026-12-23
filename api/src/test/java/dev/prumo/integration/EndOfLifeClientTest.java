package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;

class EndOfLifeClientTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final EndOfLifeClient client =
            new EndOfLifeClient(builder, TestIntegrations.properties(), TestIntegrations.caller());

    @Test
    void readsCyclesAndFindsTheOneOfAVersion() {
        server.expect(requestTo(TestIntegrations.EOL + "/api/spring-boot.json")).andRespond(
                withSuccess(Fixtures.read("external/eol-spring-boot.json"), MediaType.APPLICATION_JSON));

        List<ReleaseCycle> cycles = client.cycles("spring-boot").orElseThrow();
        ReleaseCycle boot27 = ReleaseCycle.of(cycles, "2.7.18").orElseThrow();

        assertThat(boot27.cycle()).isEqualTo("2.7");
        assertThat(boot27.eolDate()).isEqualTo(LocalDate.of(2023, 6, 30));
        assertThat(boot27.isEndOfLife(LocalDate.of(2026, 12, 16))).isTrue();
        assertThat(ReleaseCycle.of(cycles, "4.2.0").orElseThrow().isEndOfLife(LocalDate.of(2026, 12, 16)))
                .isFalse();
    }

    @Test
    void eolCanBeABooleanInsteadOfADate() {
        server.expect(requestTo(TestIntegrations.EOL + "/api/react.json")).andRespond(withSuccess(
                "[{\"cycle\":\"19\",\"eol\":false,\"latest\":\"19.3.1\"},{\"cycle\":\"16\",\"eol\":true}]",
                MediaType.APPLICATION_JSON));

        List<ReleaseCycle> cycles = client.cycles("react").orElseThrow();

        assertThat(ReleaseCycle.of(cycles, "19.0.0").orElseThrow().isEndOfLife(LocalDate.now())).isFalse();
        assertThat(ReleaseCycle.of(cycles, "16.14.0").orElseThrow().isEndOfLife(LocalDate.now())).isTrue();
    }

    @Test
    void readsReleaseDatesAndLtsGivenAsDateOrBoolean() {
        server.expect(requestTo(TestIntegrations.EOL + "/api/nodejs.json")).andRespond(
                withSuccess(Fixtures.read("external/eol-nodejs.json"), MediaType.APPLICATION_JSON));

        List<ReleaseCycle> cycles = client.cycles("nodejs").orElseThrow();
        ReleaseCycle node26 = cycles.getFirst();
        ReleaseCycle node25 = cycles.get(1);

        assertThat(node26.releaseDate()).isEqualTo(LocalDate.of(2026, 5, 5));
        assertThat(node26.latestReleaseDate()).isEqualTo(LocalDate.of(2026, 12, 17));
        assertThat(node26.isLts(LocalDate.of(2026, 9, 1))).isFalse();
        assertThat(node26.isLts(LocalDate.of(2026, 10, 28))).isTrue();
        assertThat(node26.hasLtsInfo()).isTrue();
        assertThat(node25.isLts(LocalDate.of(2026, 12, 23))).isFalse();
        assertThat(node25.hasLtsInfo()).isFalse();
    }

    @Test
    void longestCyclePrefixWins() {
        List<ReleaseCycle> cycles = List.of(
                new ReleaseCycle("3", false, null, null),
                new ReleaseCycle("3.2", true, null, null));

        assertThat(ReleaseCycle.of(cycles, "3.2.5")).map(ReleaseCycle::cycle).contains("3.2");
        assertThat(ReleaseCycle.of(cycles, "3.20.0")).map(ReleaseCycle::cycle).contains("3");
    }
}
