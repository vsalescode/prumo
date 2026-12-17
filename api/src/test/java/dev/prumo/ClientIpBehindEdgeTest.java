package dev.prumo;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import dev.prumo.analysis.AnalysisService;

/**
 * Reproduz a API atrás de uma borda como a Cloudflare, com o Tomcat de verdade: o X-Forwarded-For chega como
 * "cliente, IP da borda, balanceador interno", e o IP da borda muda a cada requisição. Com o cabeçalho do IP
 * do cliente configurado, o limite de análises conta pelo cliente, e não pela borda.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "server.tomcat.remoteip.remote-ip-header=CF-Connecting-IP",
        "prumo.rate-limit.analyses-per-window=2",
        "prumo.rate-limit.window=1m"})
class ClientIpBehindEdgeTest {

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    @MockitoBean
    private AnalysisService service;

    @Test
    void limitsByTheClientEvenWhenTheEdgeIpChangesEveryRequest() throws Exception {
        assertThat(analysis("198.51.100.10", "172.70.35.189")).isEqualTo(200);
        assertThat(analysis("198.51.100.10", "172.71.234.158")).isEqualTo(200);

        assertThat(analysis("198.51.100.10", "104.23.209.127")).isEqualTo(429);
    }

    @Test
    void anotherClientHasItsOwnLimit() throws Exception {
        assertThat(analysis("198.51.100.20", "172.70.35.189")).isEqualTo(200);
        assertThat(analysis("198.51.100.20", "172.70.35.189")).isEqualTo(200);

        assertThat(analysis("198.51.100.21", "172.70.35.189")).isEqualTo(200);
    }

    @Test
    void aForgedForwardedForDoesNotEscapeTheLimit() throws Exception {
        assertThat(analysis("198.51.100.30", "172.70.35.189", "203.0.113.1")).isEqualTo(200);
        assertThat(analysis("198.51.100.30", "172.70.35.189", "203.0.113.2")).isEqualTo(200);

        assertThat(analysis("198.51.100.30", "172.70.35.189", "203.0.113.3")).isEqualTo(429);
    }

    private int analysis(String client, String edge, String... forged) throws Exception {
        String forwardedFor = String.join(", ", forged) + (forged.length > 0 ? ", " : "")
                + client + ", " + edge + ", 10.25.190.63";
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/analyses"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .header("CF-Connecting-IP", client)
                .POST(HttpRequest.BodyPublishers.ofString("{\"type\":\"NPM\",\"content\":\"{}\"}"))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
