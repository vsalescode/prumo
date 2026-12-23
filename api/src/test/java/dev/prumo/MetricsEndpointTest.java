package dev.prumo;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

/**
 * As métricas no formato do Prometheus só aparecem quando a exposição é ligada por configuração, como faz o
 * compose do teste de carga. Na configuração padrão, a de produção, o actuator expõe só o health. Nos testes, o
 * Spring Boot desliga a exportação de métricas, e o {@code @AutoConfigureMetrics} liga de novo.
 */
class MetricsEndpointTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    static HttpResponse<String> get(int port, String path) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Nested
    @Import(TestcontainersConfiguration.class)
    @SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
    class DefaultConfiguration {

        @LocalServerPort
        private int port;

        @Test
        void exposesOnlyHealth() throws Exception {
            assertThat(get(port, "/actuator/health").statusCode()).isEqualTo(200);
            assertThat(get(port, "/actuator/prometheus").statusCode()).isEqualTo(404);
        }
    }

    @Nested
    @Import(TestcontainersConfiguration.class)
    @SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
            properties = "management.endpoints.web.exposure.include=health,prometheus")
    @AutoConfigureMetrics
    class ExposedForTheLoadTest {

        @LocalServerPort
        private int port;

        @Test
        void publishesCircuitAndCacheMetrics() throws Exception {
            HttpResponse<String> response = get(port, "/actuator/prometheus");

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body())
                    .contains("prumo_circuit_state{service=\"OSV\"}")
                    .contains("cache_gets_total");
        }
    }
}
