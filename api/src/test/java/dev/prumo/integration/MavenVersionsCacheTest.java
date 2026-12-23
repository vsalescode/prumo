package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.cache.support.NullValue;

import com.github.benmanes.caffeine.cache.Cache;

class MavenVersionsCacheTest {

    private final Cache<Object, Object> cache = IntegrationConfig
            .mavenVersionsCache(new CacheProperties(1_000, Duration.ofHours(6)))
            .executor(Runnable::run)
            .build();

    @Test
    void theLimitIsTheTotalOfVersionsNotTheNumberOfArtifacts() {
        cache.put("small:a", versions(100));
        cache.put("small:b", versions(100));
        cache.put("aws:s3", versions(900));
        cache.cleanUp();

        assertThat(weight()).isLessThanOrEqualTo(1_000);
        assertThat(cache.estimatedSize()).isLessThan(3);
    }

    @Test
    void manySmallArtifactsFitInTheSameBudget() {
        for (int i = 0; i < 40; i++) {
            cache.put("artifact:" + i, versions(20));
        }
        cache.cleanUp();

        assertThat(cache.estimatedSize()).isEqualTo(40);
        assertThat(weight()).isEqualTo(40 * 21);
    }

    @Test
    void anArtifactThatDoesNotExistStillCounts() {
        cache.put("nao:existe", NullValue.INSTANCE);

        assertThat(weight()).isEqualTo(1);
    }

    private long weight() {
        return cache.policy().eviction().orElseThrow().weightedSize().orElseThrow();
    }

    private static List<String> versions(int count) {
        return Collections.nCopies(count, "1.0.0");
    }
}
