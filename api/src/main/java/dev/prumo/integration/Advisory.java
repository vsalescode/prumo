package dev.prumo.integration;

import java.time.Instant;
import java.util.List;

/**
 * Alerta publicado no GitHub Advisory Database.
 *
 * @param description texto do alerta, cortado em {@link GitHubAdvisoryClient#MAX_DESCRIPTION} caracteres
 * @param cvssScore   nota CVSS (v4 quando houver, senão v3), ou {@code null}
 * @param packages    pacotes afetados, de qualquer ecossistema: um alerta pode cobrir npm, Maven e PyPI juntos
 */
public record Advisory(String id, String cveId, String url, String summary, String description,
                       Severity severity, Double cvssScore, Instant publishedAt, List<AffectedPackage> packages) {

    /**
     * @param ecosystem       nome do ecossistema no GitHub ({@code npm}, {@code maven}, {@code pip})
     * @param vulnerableRange faixa afetada no formato do GitHub ({@code >= 1.0.0, < 1.2.3}, {@code = 3.0.6})
     * @param firstPatched    primeira versão corrigida, ou {@code null}
     */
    public record AffectedPackage(String ecosystem, String name, String vulnerableRange, String firstPatched) {
    }
}
