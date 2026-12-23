package dev.prumo.integration;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Um ciclo de versões de um produto no endoflife.date (ex.: Spring Boot 3.2).
 *
 * @param endOfLife         {@code true} quando o endoflife.date marca o fim de suporte sem data
 * @param eolDate           data do fim de suporte, se informada
 * @param latest            última versão publicada do ciclo
 * @param releaseDate       quando o ciclo saiu, se informado
 * @param lts               {@code true} quando o endoflife.date marca o ciclo como LTS sem data
 * @param ltsDate           data em que o ciclo vira LTS, se informada (o Node.js sai como "current" e vira LTS meses depois)
 * @param latestReleaseDate quando saiu a última versão do ciclo, se informado
 * @param supportDate       fim do suporte ativo, se informado. Depois dele, só correções de segurança até o eolDate
 * @param supportEnded      {@code true} quando o endoflife.date marca o fim do suporte ativo sem data
 */
public record ReleaseCycle(String cycle, boolean endOfLife, LocalDate eolDate, String latest,
                           LocalDate releaseDate, boolean lts, LocalDate ltsDate, LocalDate latestReleaseDate,
                           LocalDate supportDate, boolean supportEnded) {

    /** Só os campos que a análise usa. */
    public ReleaseCycle(String cycle, boolean endOfLife, LocalDate eolDate, String latest) {
        this(cycle, endOfLife, eolDate, latest, null, false, null, null, null, false);
    }

    public boolean isEndOfLife(LocalDate today) {
        return endOfLife || (eolDate != null && !eolDate.isAfter(today));
    }

    /**
     * O ciclo ainda recebe correções. Sem fim anunciado, vale o fim do suporte ativo: o React nunca anuncia o fim
     * de um ciclo, mas o 18 deixou de ser mantido quando saiu o 19.
     */
    public boolean isSupported(LocalDate today) {
        if (isEndOfLife(today)) {
            return false;
        }
        boolean noAnnouncedEnd = eolDate == null;
        boolean activeSupportOver = supportEnded || (supportDate != null && !supportDate.isAfter(today));
        return !(noAnnouncedEnd && activeSupportOver);
    }

    public boolean isLts(LocalDate today) {
        return lts || (ltsDate != null && !ltsDate.isAfter(today));
    }

    /** O ciclo é ou vai ser LTS. Produtos sem nenhum ciclo assim não trabalham com LTS. */
    public boolean hasLtsInfo() {
        return lts || ltsDate != null;
    }

    /** Ciclo a que a versão pertence: {@code 3.2.5} cai em {@code 3.2}; vence o prefixo mais longo. */
    public static Optional<ReleaseCycle> of(List<ReleaseCycle> cycles, String version) {
        if (version == null) {
            return Optional.empty();
        }
        return cycles.stream()
                .filter(c -> version.equals(c.cycle())
                        || version.startsWith(c.cycle() + ".")
                        || version.startsWith(c.cycle() + "-"))
                .max(Comparator.comparingInt(c -> c.cycle().length()));
    }
}
