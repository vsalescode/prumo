package dev.prumo.release;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param refreshEnabled  liga a atualização agendada; desligada nos testes, que não podem sair para a internet
 * @param refreshInterval de quanto em quanto tempo o painel é montado de novo
 * @param retryInterval   quanto esperar para tentar de novo quando algum produto falhou na última rodada (dobra a
 *                        cada falha seguida); sem configuração, 5 minutos. Precisa ser positivo e no máximo o
 *                        {@code refreshInterval}, porque a tarefa só acorda nesse ritmo
 */
@ConfigurationProperties("prumo.releases")
public record ReleaseProperties(boolean refreshEnabled, Duration refreshInterval, Duration retryInterval) {

    public ReleaseProperties {
        if (retryInterval == null) {
            retryInterval = Duration.ofMinutes(5);
        }
        if (retryInterval.isNegative() || retryInterval.isZero()
                || (refreshInterval != null && retryInterval.compareTo(refreshInterval) > 0)) {
            throw new IllegalArgumentException(
                    "prumo.releases.retry-interval precisa ser positivo e no máximo o refresh-interval");
        }
    }
}
