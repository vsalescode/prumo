package dev.prumo.integration;

/** Serviços externos consultados durante a análise. */
public enum ExternalService {
    MAVEN_CENTRAL("Maven Central"),
    NPM_REGISTRY("npm registry"),
    OSV("OSV.dev"),
    END_OF_LIFE("endoflife.date");

    private final String displayName;

    ExternalService(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
