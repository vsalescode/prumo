package dev.prumo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Policy;

import dev.prumo.analysis.Analysis;
import dev.prumo.analysis.AnalysisRepository;
import dev.prumo.integration.CacheNames;
import dev.prumo.manifest.Ecosystem;

/** Sobe a aplicação inteira contra um Postgres real (Testcontainers) e confere as migrations. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PrumoApiApplicationTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AnalysisRepository analyses;

    @Autowired
    private CacheManager caches;

    @Test
    void flywayCreatesTheTablesInTheOwnSchemaEvenWithPublicNotEmpty() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from prumo.flyway_schema_history where success", Integer.class);
        String schema = jdbc.queryForObject(
                "select table_schema from information_schema.tables where table_name = 'analysis'", String.class);

        assertThat(applied).isPositive();
        assertThat(schema).isEqualTo("prumo");
    }

    @Test
    void analysisIsStoredWithScoreAndGrade() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        analyses.save(new Analysis(id, Ecosystem.NPM, 12, 84, "B", now));

        Analysis stored = analyses.findById(id).orElseThrow();
        assertThat(stored.getEcosystem()).isEqualTo(Ecosystem.NPM);
        assertThat(stored.getScore()).isEqualTo(84);
        assertThat(stored.getGrade()).isEqualTo("B");
        assertThat(stored.getCreatedAt()).isEqualTo(now);
    }

    @Test
    void mavenVersionsIsLimitedByHeapAndTheOtherCachesByEntries() {
        assertThat(eviction(CacheNames.MAVEN_VERSIONS).isWeighted()).isTrue();
        assertThat(eviction(CacheNames.MAVEN_VERSIONS).getMaximum()).isEqualTo(20L * 1024 * 1024);
        assertThat(eviction(CacheNames.NPM_LATEST).isWeighted()).isFalse();
        assertThat(eviction(CacheNames.NPM_LATEST).getMaximum()).isEqualTo(5_000);
    }

    @Test
    void cachesOnlyTheCheckUsesExpireInHalfAnHour() {
        assertThat(expiration(CacheNames.OSV_MALWARE)).isEqualTo(Duration.ofMinutes(30));
        assertThat(expiration(CacheNames.NPM_MANIFEST)).isEqualTo(Duration.ofMinutes(30));
        assertThat(expiration(CacheNames.PYPI_PROJECT)).isEqualTo(Duration.ofMinutes(30));
        assertThat(expiration(CacheNames.NPM_HISTORY)).isEqualTo(Duration.ofHours(6));
    }

    private Duration expiration(String name) {
        return nativeCache(name).policy().expireAfterWrite().orElseThrow().getExpiresAfter();
    }

    @SuppressWarnings("unchecked")
    private Cache<Object, Object> nativeCache(String name) {
        return (Cache<Object, Object>) caches.getCache(name).getNativeCache();
    }

    private Policy.Eviction<Object, Object> eviction(String name) {
        @SuppressWarnings("unchecked")
        Cache<Object, Object> cache = (Cache<Object, Object>) caches.getCache(name).getNativeCache();
        return cache.policy().eviction().orElseThrow();
    }
}
