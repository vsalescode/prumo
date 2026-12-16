package dev.prumo.version;

import java.util.Optional;

import dev.prumo.manifest.Ecosystem;

/** Ponto único para as regras de versão de cada ecossistema. */
public final class Versions {

    private Versions() {
    }

    /** Versão exata usada pelo projeto, se der para saber a partir do que foi declarado. */
    public static Optional<String> concrete(Ecosystem ecosystem, String declared) {
        return switch (ecosystem) {
            case MAVEN -> MavenVersions.concrete(declared);
            case NPM -> NpmVersions.concrete(declared);
        };
    }

    public static int compare(Ecosystem ecosystem, String a, String b) {
        return switch (ecosystem) {
            case MAVEN -> MavenVersions.compare(a, b);
            case NPM -> NpmVersions.compare(a, b);
        };
    }

    public static UpdateType updateType(Ecosystem ecosystem, String current, String latest) {
        if (current == null || latest == null) {
            return UpdateType.UNKNOWN;
        }
        return switch (ecosystem) {
            case MAVEN -> MavenVersions.updateType(current, latest);
            case NPM -> NpmVersions.updateType(current, latest);
        };
    }

    /** {@code a < b}, tratando versões que não dá para ler como incomparáveis ({@code false}). */
    public static boolean isLower(Ecosystem ecosystem, String a, String b) {
        try {
            return compare(ecosystem, a, b) < 0;
        } catch (RuntimeException e) {
            return false;
        }
    }
}
