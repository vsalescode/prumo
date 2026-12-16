package dev.prumo.integration;

/** Caches das respostas externas (configurados no application.yml). */
public final class CacheNames {

    public static final String MAVEN_VERSIONS = "maven-versions";
    public static final String NPM_LATEST = "npm-latest";
    public static final String OSV_QUERIES = "osv-queries";
    public static final String OSV_VULNERABILITIES = "osv-vulnerabilities";
    public static final String END_OF_LIFE = "end-of-life";

    private CacheNames() {
    }
}
