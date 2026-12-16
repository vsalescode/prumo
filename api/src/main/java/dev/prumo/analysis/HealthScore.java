package dev.prumo.analysis;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

import dev.prumo.integration.Severity;
import dev.prumo.version.UpdateType;

/**
 * Nota de saúde, de 0 a 100.
 *
 * <p>Cada dependência começa com 100 e perde pontos por atraso de versão, por vulnerabilidade e por estar
 * num ciclo sem suporte. A nota do projeto é a média das dependências avaliadas, com dois tetos: uma
 * vulnerabilidade alta limita a nota a 69 (no máximo D) e uma crítica, a 59 (F).
 */
final class HealthScore {

    static final int HIGH_VULNERABILITY_CAP = 69;
    static final int CRITICAL_VULNERABILITY_CAP = 59;

    private HealthScore() {
    }

    /**
     * @param vulnerabilities gravidades encontradas, ou {@code null} se não deu para consultar
     * @param endOfLife       {@code null} se não se sabe
     * @return nota da dependência, ou {@code null} se só se sabe que não há vulnerabilidade conhecida (o que
     *         também acontece com artefatos privados, que nenhum registro conhece)
     */
    static Integer ofDependency(UpdateType update, List<Severity> vulnerabilities, Boolean endOfLife) {
        boolean noVulnerabilities = vulnerabilities == null || vulnerabilities.isEmpty();
        if (update == UpdateType.UNKNOWN && noVulnerabilities && endOfLife == null) {
            return null;
        }
        int penalty = switch (update) {
            case MAJOR -> 25;
            case MINOR -> 10;
            case PATCH -> 3;
            case NONE, UNKNOWN -> 0;
        };
        if (vulnerabilities != null) {
            for (Severity severity : vulnerabilities) {
                penalty += switch (severity) {
                    case CRITICAL -> 60;
                    case HIGH -> 40;
                    case MEDIUM -> 20;
                    case LOW -> 10;
                    case UNKNOWN -> 15;
                };
            }
        }
        if (Boolean.TRUE.equals(endOfLife)) {
            penalty += 40;
        }
        return Math.max(0, 100 - penalty);
    }

    /** Média das notas conhecidas, com os tetos por vulnerabilidade; {@code null} se nenhuma foi avaliada. */
    static Integer ofProject(Collection<Integer> dependencyScores, Collection<Severity> allVulnerabilities) {
        List<Integer> known = dependencyScores.stream().filter(Objects::nonNull).toList();
        if (known.isEmpty()) {
            return null;
        }
        int score = (int) Math.round(known.stream().mapToInt(Integer::intValue).average().orElse(0));
        if (allVulnerabilities.contains(Severity.CRITICAL)) {
            score = Math.min(score, CRITICAL_VULNERABILITY_CAP);
        } else if (allVulnerabilities.contains(Severity.HIGH)) {
            score = Math.min(score, HIGH_VULNERABILITY_CAP);
        }
        return score;
    }

    static String grade(Integer score) {
        if (score == null) {
            return null;
        }
        if (score >= 90) {
            return "A";
        }
        if (score >= 80) {
            return "B";
        }
        if (score >= 70) {
            return "C";
        }
        if (score >= 60) {
            return "D";
        }
        return "F";
    }
}
