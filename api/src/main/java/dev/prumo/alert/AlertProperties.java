package dev.prumo.alert;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param refreshEnabled       liga a atualização agendada; desligada nos testes, que não podem sair para a internet
 * @param refreshInterval      de quanto em quanto tempo as abas são recarregadas das fontes
 * @param maxConcurrentLookups consultas de histórico ao mesmo tempo, para conter memória e não sobrecarregar os registros
 */
@ConfigurationProperties("prumo.alerts")
public record AlertProperties(boolean refreshEnabled, Duration refreshInterval, int maxConcurrentLookups) {
}
