package dev.prumo.integration;

/** Serviços externos consultados pelo Prumo. */
public enum ExternalService {
    MAVEN_CENTRAL("Maven Central"),
    NPM_REGISTRY("npm registry"),
    /** Histórico de pacotes no npm, para as abas de alertas: circuito separado para não afetar a análise. */
    NPM_HISTORY("npm registry"),
    PYPI("PyPI"),
    OSV("OSV.dev"),
    END_OF_LIFE("endoflife.date"),
    GITHUB_ADVISORIES("GitHub Advisory Database");

    private final String displayName;

    ExternalService(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
