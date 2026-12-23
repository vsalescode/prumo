package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.cache.support.NullValue;
import org.springframework.util.unit.DataSize;

import com.github.benmanes.caffeine.cache.Cache;

class MavenVersionsCacheTest {

    private static final MavenVersionsWeigher WEIGHER = new MavenVersionsWeigher();

    private final Cache<Object, Object> cache = cacheOf(DataSize.ofKilobytes(100));

    @Test
    void theLimitIsTheHeapOfTheVersionsNotTheNumberOfArtifacts() {
        cache.put("small:a", versions(100));
        cache.put("small:b", versions(100));
        cache.put("aws:s3", versions(1_900));
        cache.cleanUp();

        assertThat(weight()).isLessThanOrEqualTo(100 * 1024);
        assertThat(cache.estimatedSize()).isLessThan(3);
    }

    @Test
    void manySmallArtifactsFitInTheSameBudget() {
        for (int i = 0; i < 40; i++) {
            cache.put("artifact:" + i, versions(20));
        }
        cache.cleanUp();

        assertThat(cache.estimatedSize()).isEqualTo(40);
    }

    @Test
    void aShortVersionCostsAboutFiftyBytes() {
        int oneVersion = WEIGHER.weigh("g:a", versions(1));
        int thousandVersions = WEIGHER.weigh("g:a", versions(1_001));

        assertThat((thousandVersions - oneVersion) / 1_000).isBetween(50, 60);
    }

    @Test
    void anArtifactThatDoesNotExistPaysForTheEntryAndTheKey() {
        int shortKey = WEIGHER.weigh("nao:existe", NullValue.INSTANCE);
        int longKey = WEIGHER.weigh("x".repeat(600) + ":y", NullValue.INSTANCE);

        assertThat(shortKey).isGreaterThan(MavenVersionsWeigher.ENTRY);
        assertThat(longKey - shortKey).isGreaterThanOrEqualTo(590);
    }

    @Test
    void inventedCoordinatesCannotGrowTheCachePastItsLimit() {
        for (int i = 0; i < 5_000; i++) {
            cache.put("inventado" + i + ":" + "x".repeat(500), NullValue.INSTANCE);
        }
        cache.cleanUp();

        assertThat(weight()).isLessThanOrEqualTo(100 * 1024);
        assertThat(cache.estimatedSize()).isLessThan(200);
    }

    @Test
    void keysOutsideLatin1CountTwoBytesPerCharacter() {
        long latin = MavenVersionsWeigher.string("a".repeat(104));
        long wide = MavenVersionsWeigher.string("ã".repeat(103) + "\u4e00");

        assertThat(wide - latin).isEqualTo(104);
    }

    @Test
    void missingSettingsFallBackToDefaults() {
        MavenVersionsCacheProperties properties = new MavenVersionsCacheProperties(null, null);

        assertThat(properties.maxSize()).isEqualTo(DataSize.ofMegabytes(20));
        assertThat(properties.ttl()).isEqualTo(Duration.ofHours(6));
    }

    @Test
    void aZeroSizeIsRejectedInsteadOfSilentlyCachingNothing() {
        assertThatThrownBy(() -> new MavenVersionsCacheProperties(DataSize.ofBytes(0), Duration.ofHours(6)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MavenVersionsCacheProperties(DataSize.ofMegabytes(20), Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private long weight() {
        return cache.policy().eviction().orElseThrow().weightedSize().orElseThrow();
    }

    private static Cache<Object, Object> cacheOf(DataSize size) {
        return IntegrationConfig.mavenVersionsCache(new MavenVersionsCacheProperties(size, Duration.ofHours(6)))
                .executor(Runnable::run)
                .build();
    }

    private static List<String> versions(int count) {
        return Collections.nCopies(count, "1.0.0");
    }
}
