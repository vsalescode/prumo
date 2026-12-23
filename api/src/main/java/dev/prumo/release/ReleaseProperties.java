package dev.prumo.release;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param refreshEnabled  liga a atualização agendada; desligada nos testes, que não podem sair para a internet
 * @param refreshInterval de quanto em quanto tempo o painel é montado de novo
 */
@ConfigurationProperties("prumo.releases")
public record ReleaseProperties(boolean refreshEnabled, Duration refreshInterval) {
}
