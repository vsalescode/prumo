package dev.prumo.release;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * O painel "Qual versão eu instalo?": para cada produto, a versão que vale instalar hoje.
 *
 * @param updatedAt a consulta mais antiga entre os produtos da lista: todos estão pelo menos tão atualizados quanto ela
 * @param complete  {@code false} quando algum produto ficou de fora ou está atrasado, isto é, ficou mais de duas
 *                  atualizações sem resposta; {@code warnings} diz por quê. Uma falha só, com a versão da hora
 *                  anterior, não conta: a idade já aparece no {@code updatedAt}
 */
public record CurrentReleases(Instant updatedAt, boolean complete, List<String> warnings,
                              List<ProductReleases> products) {

    /**
     * @param usesLts         o produto trabalha com versões LTS. Com {@code recommended.lts} falso, está sem LTS com
 *                        suporte agora e a indicação é o ciclo mais novo
     * @param recommended     o ciclo para instalar: o LTS mais novo com suporte ou, sem LTS, o mais novo com suporte
     * @param newest          o ciclo mais novo, quando não é o recomendado (um "current" do Node.js, por exemplo)
     * @param oldestSupported o ciclo mais antigo que ainda tem suporte; abaixo dele, nada recebe correção.
     *                        Vazio quando só o recomendado tem suporte
     * @param url             a página do produto no endoflife.date
     */
    public record ProductReleases(TrackedProduct product, String name, TrackedProduct.Category category,
                                  boolean usesLts, Cycle recommended, Cycle newest, String oldestSupported,
                                  String url) {
    }

    /**
     * @param lts     o ciclo já é LTS
     * @param eolDate fim do suporte; vazio quando não há data prevista
     */
    public record Cycle(String cycle, String latest, LocalDate latestReleaseDate, LocalDate releaseDate,
                        boolean lts, LocalDate eolDate) {
    }
}
