package dev.prumo.web;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Chama a URL pública da própria API de tempos em tempos, para a instância não ficar ociosa entre uma
 * análise e outra. A chamada sai pela internet e volta pela entrada pública, então conta como tráfego.
 *
 * <p>Só liga quando {@code prumo.keep-alive.url} tem valor; rodando local, fica desligado.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnExpression("!'${prumo.keep-alive.url:}'.isBlank()")
public class KeepAlive {

    private static final Logger log = LoggerFactory.getLogger(KeepAlive.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final URI url;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

    public KeepAlive(@Value("${prumo.keep-alive.url}") String url) {
        this.url = URI.create(url.strip());
        log.info("Ping de atividade ligado para {}", this.url);
    }

    @Scheduled(fixedDelayString = "${prumo.keep-alive.interval:10m}", initialDelayString = "${prumo.keep-alive.interval:10m}")
    public void ping() {
        try {
            HttpResponse<Void> response = http.send(
                    HttpRequest.newBuilder(url).timeout(TIMEOUT).GET().build(),
                    HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() >= 400) {
                log.warn("Ping de atividade respondeu {}", response.statusCode());
            } else {
                log.debug("Ping de atividade: {}", response.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // Falhar aqui não pode derrubar nada: no próximo intervalo ele tenta de novo.
            log.warn("Ping de atividade falhou: {}", e.toString());
        }
    }
}
