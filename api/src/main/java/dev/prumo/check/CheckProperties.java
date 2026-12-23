package dev.prumo.check;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxPackages          máximo de nomes por verificação
 * @param maxConcurrentLookups consultas externas simultâneas por verificação
 * @param timeout              prazo total; o pacote cuja resposta não chegou até lá sai como "não deu para conferir"
 */
@ConfigurationProperties("prumo.check")
public record CheckProperties(int maxPackages, int maxConcurrentLookups, Duration timeout) {
}
