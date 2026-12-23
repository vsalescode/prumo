package dev.prumo.integration;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Limites do cache {@code maven-versions}, que guarda a lista inteira de versões de cada artefato. Os outros caches
 * seguem o {@code spring.cache.caffeine.spec}.
 *
 * <p>Sem a configuração, valem 20 MB e 6 horas. Um tamanho zero ou negativo é recusado na subida, porque deixaria o
 * cache sem guardar nada e sem dar erro.
 *
 * @param maxSize quanto de heap, estimado por {@link MavenVersionsWeigher}, o cache pode ocupar
 * @param ttl     validade de cada lista
 */
@ConfigurationProperties("prumo.cache.maven-versions")
public record MavenVersionsCacheProperties(DataSize maxSize, Duration ttl) {

    public MavenVersionsCacheProperties {
        if (maxSize == null) {
            maxSize = DataSize.ofMegabytes(20);
        }
        if (ttl == null) {
            ttl = Duration.ofHours(6);
        }
        if (maxSize.toBytes() <= 0 || ttl.isNegative() || ttl.isZero()) {
            throw new IllegalArgumentException("prumo.cache.maven-versions precisa de max-size e ttl positivos");
        }
    }
}
