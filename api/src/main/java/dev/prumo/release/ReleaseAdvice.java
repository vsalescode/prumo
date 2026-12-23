package dev.prumo.release;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import dev.prumo.integration.ReleaseCycle;
import dev.prumo.release.CurrentReleases.Cycle;
import dev.prumo.release.CurrentReleases.ProductReleases;

/**
 * Escolhe a versão a instalar a partir dos ciclos do endoflife.date, que vêm do mais novo para o mais antigo.
 *
 * <p>Só contam ciclos que já saíram e ainda têm suporte. Se o produto trabalha com LTS, a recomendação é o LTS
 * mais novo; se não, o ciclo mais novo. Um produto com LTS que fique sem nenhum LTS com suporte também recebe o
 * ciclo mais novo, para a pessoa não ficar sem resposta; a tela mostra que a indicada não é LTS. Ciclos LTS existem para quem quer estabilidade e correções por mais
 * tempo, que é o caso de quem está começando e segue um tutorial.
 */
final class ReleaseAdvice {

    private static final String PRODUCT_PAGE = "https://endoflife.date/";

    private ReleaseAdvice() {
    }

    static Optional<ProductReleases> advise(TrackedProduct product, List<ReleaseCycle> cycles, LocalDate today) {
        List<ReleaseCycle> supported = cycles.stream()
                .filter(c -> c.releaseDate() == null || !c.releaseDate().isAfter(today))
                .filter(c -> c.isSupported(today))
                .toList();
        if (supported.isEmpty()) {
            return Optional.empty();
        }
        boolean usesLts = cycles.stream().anyMatch(ReleaseCycle::hasLtsInfo);
        ReleaseCycle newest = supported.getFirst();
        ReleaseCycle recommended = usesLts
                ? supported.stream().filter(c -> c.isLts(today)).findFirst().orElse(newest)
                : newest;
        ReleaseCycle oldest = supported.getLast();

        return Optional.of(new ProductReleases(product, product.displayName(), product.category(), usesLts,
                cycle(recommended, today),
                newest == recommended ? null : cycle(newest, today),
                supported.size() == 1 ? null : oldest.cycle(),
                PRODUCT_PAGE + product.endOfLifeId()));
    }

    private static Cycle cycle(ReleaseCycle cycle, LocalDate today) {
        return new Cycle(cycle.cycle(), cycle.latest(), cycle.latestReleaseDate(), cycle.releaseDate(),
                cycle.isLts(today), cycle.eolDate());
    }
}
