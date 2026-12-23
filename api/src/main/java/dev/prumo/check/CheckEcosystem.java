package dev.prumo.check;

import java.util.Locale;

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
}
