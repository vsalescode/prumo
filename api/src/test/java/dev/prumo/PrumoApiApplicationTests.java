package dev.prumo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import dev.prumo.analysis.Analysis;
import dev.prumo.analysis.AnalysisRepository;
import dev.prumo.manifest.Ecosystem;

/** Sobe a aplicação inteira contra um Postgres real (Testcontainers) e confere as migrations. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PrumoApiApplicationTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AnalysisRepository analyses;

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
}
