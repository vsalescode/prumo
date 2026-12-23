package dev.prumo.check;

import java.util.Locale;

import dev.prumo.integration.ExternalService;
import dev.prumo.integration.NpmRegistryClient;
import dev.prumo.integration.PypiClient;

/** Ecossistemas da verificação "esse pacote existe mesmo?". O Maven fica para depois. */
public enum CheckEcosystem {
    NPM,
    PYPI;

    /**
     * Nome na forma em que dois nomes iguais para o registro ficam iguais aqui. No PyPI segue a PEP 503: maiúsculas e
     * qualquer sequência de {@code -}, {@code _} e {@code .} não contam ({@code Typing_Extensions} é
     * {@code typing-extensions}). No npm conta só a caixa: nomes novos já são minúsculos, e os antigos com maiúscula
     * ({@code JSONStream}) ficam perto o bastante dos minúsculos para quem digita.
     */
    public String normalize(String name) {
        String lower = name.strip().toLowerCase(Locale.ROOT);
        return this == PYPI ? lower.replaceAll("[-_.]+", "-") : lower;
    }

    /** Nome que o registro aceita; nulo e vazio não são. */
    public boolean isValidName(String name) {
        return switch (this) {
            case NPM -> NpmRegistryClient.isValidName(name);
            case PYPI -> PypiClient.isValidName(name);
        };
    }

    /** Nome do ecossistema nas consultas ao OSV. */
    public String osvName() {
        return switch (this) {
            case NPM -> "npm";
            case PYPI -> "PyPI";
        };
    }

    /** Serviço que responde pelo registro, para dizer quem não respondeu. */
    ExternalService registry() {
        return switch (this) {
            case NPM -> ExternalService.NPM_CHECK;
            case PYPI -> ExternalService.PYPI_CHECK;
        };
    }
}
