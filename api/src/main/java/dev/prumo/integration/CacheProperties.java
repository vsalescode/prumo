package dev.prumo.integration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limites do cache {@code maven-versions}, o único que guarda listas inteiras. Os outros caches seguem o
 * {@code spring.cache.caffeine.spec}.
 *
 * @param mavenVersionsMaxVersions quantas versões, somando todos os artefatos, o cache guarda. Cada versão
 *                                 ocupa uns 56 bytes no heap.
 * @param mavenVersionsTtl         validade de cada lista
 */
@ConfigurationProperties("prumo.cache")
public record CacheProperties(long mavenVersionsMaxVersions, Duration mavenVersionsTtl) {
}
