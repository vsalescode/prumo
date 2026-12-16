package dev.prumo.manifest;

/** Ecossistema de pacotes de onde vem o manifesto. */
public enum Ecosystem {
    /** {@code pom.xml} (Maven Central). */
    MAVEN,
    /** {@code package.json} (npm registry). */
    NPM
}
