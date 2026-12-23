package dev.prumo.integration;

/** Serviços externos consultados pelo Prumo. */
public enum ExternalService {
    MAVEN_CENTRAL("Maven Central"),
    /** Histórico de artefatos no Maven Central, para as abas de alertas: circuito separado para não afetar a análise. */
    MAVEN_HISTORY("Maven Central"),
    NPM_REGISTRY("npm registry"),
    /** Histórico de pacotes no npm, para as abas de alertas: circuito separado para não afetar a análise. */
    NPM_HISTORY("npm registry"),
    /** Manifesto e histórico do npm para a verificação de pacotes: circuito separado da análise e das abas de alertas. */
    NPM_CHECK("npm registry"),
    NPM_DOWNLOADS("npm downloads"),
    PYPI("PyPI"),
    /** Projeto do PyPI para a verificação de pacotes: circuito separado para não afetar as abas de alertas. */
    PYPI_CHECK("PyPI"),
    OSV("OSV.dev"),
    /** OSV para a verificação de pacotes: circuito separado para não afetar a análise. */
    OSV_CHECK("OSV.dev"),
    END_OF_LIFE("endoflife.date"),
    /** endoflife.date para o painel de versões: circuito separado para a atualização não afetar a análise. */
    END_OF_LIFE_RELEASES("endoflife.date"),
    GITHUB_ADVISORIES("GitHub Advisory Database");

    private final String displayName;

    ExternalService(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
