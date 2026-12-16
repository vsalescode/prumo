package dev.prumo.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.prumo.integration.Severity;
import dev.prumo.version.UpdateType;

class HealthScoreTest {

    @Test
    void upToDateDependencyWithoutProblemsScores100() {
        assertThat(HealthScore.ofDependency(UpdateType.NONE, List.of(), false)).isEqualTo(100);
    }

    @Test
    void penaltiesAddUpAndStopAtZero() {
        assertThat(HealthScore.ofDependency(UpdateType.MAJOR, List.of(Severity.MEDIUM), null)).isEqualTo(55);
        assertThat(HealthScore.ofDependency(UpdateType.MINOR, List.of(Severity.CRITICAL, Severity.HIGH), true))
                .isZero();
    }

    @Test
    void dependencyWithoutAnyInformationHasNoScore() {
        assertThat(HealthScore.ofDependency(UpdateType.UNKNOWN, null, null)).isNull();
        // Artefato privado: nenhum registro conhece, e por isso o OSV também não acha nada.
        assertThat(HealthScore.ofDependency(UpdateType.UNKNOWN, List.of(), null)).isNull();
    }

    @Test
    void projectScoreIsTheAverageOfKnownScores() {
        assertThat(HealthScore.ofProject(Arrays.asList(100, 80, null), List.of())).isEqualTo(90);
        assertThat(HealthScore.ofProject(Arrays.asList(null, null), List.of())).isNull();
    }

    @Test
    void highAndCriticalVulnerabilitiesCapTheProjectScore() {
        assertThat(HealthScore.ofProject(List.of(100, 100, 100), List.of(Severity.HIGH))).isEqualTo(69);
        assertThat(HealthScore.ofProject(List.of(100, 100, 100), List.of(Severity.CRITICAL))).isEqualTo(59);
        assertThat(HealthScore.ofProject(List.of(100, 100, 100), List.of(Severity.LOW))).isEqualTo(100);
    }

    @Test
    void gradeBoundaries() {
        assertThat(HealthScore.grade(90)).isEqualTo("A");
        assertThat(HealthScore.grade(89)).isEqualTo("B");
        assertThat(HealthScore.grade(70)).isEqualTo("C");
        assertThat(HealthScore.grade(60)).isEqualTo("D");
        assertThat(HealthScore.grade(59)).isEqualTo("F");
        assertThat(HealthScore.grade(null)).isNull();
    }
}
