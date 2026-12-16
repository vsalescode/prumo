package dev.prumo.analysis;

import java.util.Map;
import java.util.Optional;

import dev.prumo.manifest.Dependency;
import dev.prumo.manifest.Ecosystem;

/**
 * Liga dependências a produtos do endoflife.date. Só entram tecnologias com ciclos de suporte
 * publicados e cuja versão do artefato acompanha a do produto.
 */
final class SupportCatalog {

    /** groupId (exato) → produto. */
    private static final Map<String, String> MAVEN_GROUPS = Map.ofEntries(
            Map.entry("org.springframework.boot", "spring-boot"),
            Map.entry("org.springframework", "spring-framework"),
            Map.entry("org.springframework.security", "spring-security"),
            Map.entry("org.hibernate.orm", "hibernate-orm"),
            Map.entry("org.apache.logging.log4j", "log4j"),
            Map.entry("org.apache.tomcat.embed", "tomcat"),
            Map.entry("io.quarkus", "quarkus-framework"),
            Map.entry("io.micronaut", "micronaut"));

    /** Artefatos que não seguem a regra do groupId. */
    private static final Map<String, String> MAVEN_ARTIFACTS = Map.of(
            "org.hibernate:hibernate-core", "hibernate-orm",
            "org.jetbrains.kotlin:kotlin-stdlib", "kotlin");

    /** Nome do pacote npm → produto. */
    private static final Map<String, String> NPM_PACKAGES = Map.ofEntries(
            Map.entry("react", "react"),
            Map.entry("react-dom", "react"),
            Map.entry("@angular/core", "angular"),
            Map.entry("vue", "vue"),
            Map.entry("next", "nextjs"),
            Map.entry("nuxt", "nuxt"),
            Map.entry("express", "express"),
            Map.entry("@nestjs/core", "nestjs"),
            Map.entry("svelte", "svelte"),
            Map.entry("jquery", "jquery"),
            Map.entry("electron", "electron"));

    private SupportCatalog() {
    }

    static Optional<String> productOf(Dependency dependency) {
        String coordinate = dependency.coordinate();
        if (dependency.ecosystem() == Ecosystem.NPM) {
            return Optional.ofNullable(NPM_PACKAGES.get(coordinate));
        }
        String byArtifact = MAVEN_ARTIFACTS.get(coordinate);
        if (byArtifact != null) {
            return Optional.of(byArtifact);
        }
        return Optional.ofNullable(dependency.group()).map(MAVEN_GROUPS::get);
    }
}
