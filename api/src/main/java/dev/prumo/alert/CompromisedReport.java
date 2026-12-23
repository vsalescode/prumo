package dev.prumo.alert;

import java.time.Instant;
import java.util.List;

/**
 * Aba "Comprometidos": pacotes maliciosos e versões sequestradas mais recentes de um ecossistema.
 *
 * @param updatedAt quando a cópia servida foi buscada nas fontes
 * @param complete  {@code false} quando a última atualização falhou e a cópia servida ficou para trás, ou quando
 *                  não deu para conferir o histórico de algum pacote
 */
public record CompromisedReport(AlertEcosystem ecosystem, Instant updatedAt, boolean complete, List<String> warnings,
                                List<CompromisedPackage> packages) {

    /**
     * @param affectedRanges faixas afetadas no formato do GitHub ({@code = 3.0.6}, {@code >= 0})
     * @param details        explicação própria do alerta, ou {@code null} quando o GitHub usou o texto padrão de malware
     * @param packageSince   primeira publicação do pacote, quando o histórico foi consultado e o registro informa
     * @param versionCount   versões que o registro conhece, quando o histórico foi consultado
     */
    public record CompromisedPackage(String advisoryId, String name, List<String> affectedRanges, Kind kind,
                                     String summary, String details, Instant publishedAt, String url,
                                     Instant packageSince, Integer versionCount) {
    }

    public enum Kind {
        /** Pacote que já existia e era usado, com uma ou mais versões trocadas por código malicioso. */
        HIJACKED,
        /** Pacote criado para atacar: typosquatting, nome inventado por IA, isca. */
        MALICIOUS,
        /** Não deu para consultar o histórico do pacote no registro. */
        UNVERIFIED
    }
}
