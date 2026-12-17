package dev.prumo.analysis;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import dev.prumo.integration.Severity;
import dev.prumo.manifest.Dependency;
import dev.prumo.manifest.Ecosystem;
import dev.prumo.version.UpdateType;

/**
 * Relatório de saúde de um manifesto.
 *
 * @param score    nota de 0 a 100, ou {@code null} se nenhuma dependência pôde ser avaliada
 * @param grade    conceito de A a F correspondente à nota
 * @param complete {@code false} se algum serviço externo falhou e o relatório pode estar incompleto
 * @param warnings avisos para o usuário (serviço fora do ar, dependências sem versão etc.)
 */
public record AnalysisReport(
        UUID id,
        Ecosystem type,
        Instant analyzedAt,
        Integer score,
        String grade,
        boolean complete,
        Summary summary,
        List<DependencyReport> dependencies,
        List<String> warnings) {

    /** Contagens para o topo do relatório. */
    public record Summary(int total, int upToDate, int outdated, int vulnerable, int endOfLife, int unknown) {
    }

    /**
     * @param resolvedVersion versão exata considerada (a mínima do intervalo, no npm)
     * @param vulnerabilities {@code null} se não deu para consultar
     * @param support         {@code null} se a dependência não está no catálogo de fim de suporte
     * @param score           nota da dependência, ou {@code null} se não há informação sobre ela
     */
    public record DependencyReport(
            String coordinate,
            String scope,
            String declaredVersion,
            Dependency.VersionStatus versionStatus,
            String resolvedVersion,
            String latestVersion,
            UpdateType update,
            List<VulnerabilityReport> vulnerabilities,
            SupportReport support,
            Integer score) {
    }

    /**
     * @param fixedWithinRange no npm, se o intervalo declarado já aceita a versão corrigida: um
     *                         {@code npm update} resolve sem mexer no package.json, e a vulnerabilidade não
     *                         entra na nota (docs/adr/0005)
     */
    public record VulnerabilityReport(String id, String summary, Severity severity, List<String> aliases,
                                      String fixedIn, boolean fixedWithinRange, String url) {

        boolean countsForScore() {
            return !fixedWithinRange;
        }
    }

    /**
     * @param eolDate   data do fim de suporte do ciclo, se publicada
     * @param endOfLife se o ciclo já está sem suporte na data da análise
     */
    public record SupportReport(String product, String cycle, LocalDate eolDate, boolean endOfLife,
                                String latestInCycle) {
    }
}
