package dev.prumo.alert;

/** Ecossistemas das abas de alertas. O PyPI só existe aqui por enquanto: ainda não há leitor de manifesto para ele. */
public enum AlertEcosystem {
    NPM("npm"),
    MAVEN("maven"),
    PYPI("pip");

    private final String github;

    AlertEcosystem(String github) {
        this.github = github;
    }

    /** Nome do ecossistema no GitHub Advisory Database. */
    public String github() {
        return github;
    }
}
