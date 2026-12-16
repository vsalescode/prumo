package dev.prumo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Sobe a aplicação inteira contra um Postgres real (Testcontainers) e confere as migrations. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class PrumoApiApplicationTests {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void flywayCreatesTheSchema() {
        Integer applied = jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success", Integer.class);
        Integer analyses = jdbc.queryForObject("select count(*) from analysis", Integer.class);

        assertThat(applied).isPositive();
        assertThat(analyses).isZero();
    }
}
