package dev.prumo.alert;

import java.time.Instant;
import java.util.List;

import dev.prumo.integration.Severity;

/**
 * Aba "Vulnerabilidades": vulnerabilidades revisadas mais recentes de um ecossistema.
 *
 * @param updatedAt quando a cópia servida foi buscada nas fontes
 * @param complete  {@code false} quando a última atualização falhou e a cópia servida ficou para trás
 */
public record VulnerabilitiesReport(AlertEcosystem ecosystem, Instant updatedAt, boolean complete,
                                    List<String> warnings, List<RecentVulnerability> vulnerabilities) {

    /** @param packages só os pacotes do ecossistema pedido; o mesmo alerta pode cobrir outros */
    public record RecentVulnerability(String id, String cveId, String summary, Severity severity, Double cvssScore,
                                      Instant publishedAt, String url, List<AffectedPackage> packages) {
    }

    /**
     * @param affectedRange faixa afetada no formato do GitHub ({@code >= 2.1.1, < 3.3.0})
     * @param fixedIn       primeira versão corrigida, ou {@code null} se ainda não há correção
     */
    public record AffectedPackage(String name, String affectedRange, String fixedIn) {
    }
}
