package dev.prumo.integration;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Um ciclo de versões de um produto no endoflife.date (ex.: Spring Boot 3.2).
 *
 * @param endOfLife {@code true} quando o endoflife.date marca o fim de suporte sem data
 * @param eolDate   data do fim de suporte, se informada
 * @param latest    última versão publicada do ciclo
 */
public record ReleaseCycle(String cycle, boolean endOfLife, LocalDate eolDate, String latest) {

    public boolean isEndOfLife(LocalDate today) {
        return endOfLife || (eolDate != null && !eolDate.isAfter(today));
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
