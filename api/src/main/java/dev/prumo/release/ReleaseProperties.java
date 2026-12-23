package dev.prumo.release;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param refreshEnabled  liga a atualização agendada; desligada nos testes, que não podem sair para a internet
 * @param refreshInterval de quanto em quanto tempo o painel é montado de novo
 * @param retryInterval   quanto esperar para tentar de novo quando algum produto falhou na última rodada; sem
 *                        configuração, 5 minutos
 */
@ConfigurationProperties("prumo.releases")
public record ReleaseProperties(boolean refreshEnabled, Duration refreshInterval, Duration retryInterval) {

    public ReleaseProperties {
        if (retryInterval == null) {
            retryInterval = Duration.ofMinutes(5);
        }
    }
}
