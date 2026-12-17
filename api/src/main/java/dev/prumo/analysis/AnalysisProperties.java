package dev.prumo.analysis;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param maxDependencies      máximo de dependências por análise
 * @param maxConcurrentLookups consultas externas simultâneas por análise
 * @param timeout              prazo total da análise; o que não chegar até lá fica como desconhecido
 */
@ConfigurationProperties("prumo.analysis")
public record AnalysisProperties(int maxDependencies, int maxConcurrentLookups, Duration timeout) {
}
