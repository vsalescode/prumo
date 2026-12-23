package dev.prumo.check;

/**
 * Algo nos dados de um pacote que pede atenção antes de instalar.
 *
 * @param kind   o que foi encontrado
 * @param detail complemento, conforme o tipo (ver cada {@link Kind}), ou {@code null}
 */
public record RiskSignal(Kind kind, String detail) {

    public enum Kind {
        /** Registro de malware que vale para o pacote, ou para a versão que se instala hoje. Detalhe: os IDs. */
        MALWARE,
        /** Malware só em versões específicas de um pacote estabelecido, como num sequestro. Detalhe: as versões, ou o ID do registro quando ele só traz faixas. */
        COMPROMISED_VERSIONS,
        /** O npm trocou o pacote pelo marcador {@code 0.0.1-security}. */
        REMOVED_BY_NPM,
        /** Primeira publicação há menos de {@link RiskAssessor#NEW_DAYS} dias. Detalhe: os dias, ou nulo sem data. */
        NEW,
        /** Menos de {@link RiskAssessor#FEW_WEEKLY_DOWNLOADS} downloads na semana (npm). Detalhe: o número, ou nulo. */
        FEW_DOWNLOADS,
        /** Fora da lista dos mais baixados do PyPI, que não informa downloads. */
        LITTLE_USED,
        /** Nome parecido com o de um pacote popular. Detalhe: o nome popular. */
        LOOKALIKE,
        /** Scripts que rodam sozinhos na instalação. Detalhe: os nomes, separados por vírgula. */
        INSTALL_SCRIPTS,
        /** O pacote não diz onde está o código-fonte. */
        NO_REPOSITORY,
        /** Descontinuado, retirado ou inativo. Detalhe: a mensagem do registro. */
        DEPRECATED
    }
}
