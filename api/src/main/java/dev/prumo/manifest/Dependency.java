package dev.prumo.manifest;

import java.util.Objects;

/**
 * Uma dependência declarada em um manifesto.
 *
 * @param ecosystem ecossistema de origem
 * @param group     groupId no Maven; prefixo com {@code @} no npm ({@code @types}), ou {@code null}
 * @param name      artifactId no Maven; nome do pacote no npm
 * @param version   versão declarada (já com propriedades resolvidas), ou {@code null} se não declarada
 * @param scope     escopo: {@code compile}, {@code test}, {@code managed} (Maven) ou {@code runtime}/{@code dev} (npm)
 * @param status    situação da versão declarada
 */
public record Dependency(
        Ecosystem ecosystem,
        String group,
        String name,
        String version,
        String scope,
        VersionStatus status) {

    public Dependency {
        Objects.requireNonNull(ecosystem, "ecosystem");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(status, "status");
    }

    /** Coordenada legível: {@code group:name} no Maven, {@code group/name} no npm. */
    public String coordinate() {
        if (group == null) {
            return name;
        }
        return ecosystem == Ecosystem.MAVEN ? group + ":" + name : group + "/" + name;
    }

    /** Situação da versão encontrada no manifesto. */
    public enum VersionStatus {
        /** Versão explícita e resolvida. */
        DECLARED,
        /** Sem versão: vem do parent/BOM (dependencyManagement) e não está no arquivo. */
        INHERITED,
        /** Usa uma propriedade {@code ${...}} que não está definida no arquivo. */
        UNRESOLVED
    }
}
