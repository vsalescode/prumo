package dev.prumo.integration;

/**
 * O que a API JSON do PyPI diz sobre um projeto.
 *
 * @param history       primeira publicação e número de versões
 * @param latestVersion versão atual do projeto
 * @param deprecation   motivo da retirada ({@code yanked}) da versão que o PyPI põe no {@code info}, ou a marca de
 *                      projeto inativo, ou {@code null} se nenhuma das duas. O PyPI escolhe para o {@code info} a
 *                      última versão não retirada, então a retirada só aparece quando todas foram retiradas. O PyPI
 *                      não tem um "descontinuado" como o do npm.
 * @param repository    link {@code https} do código-fonte, ou {@code null} se o projeto não declara um válido
 */
public record PypiProject(PackageHistory history, String latestVersion, String deprecation, String repository) {

    /** Classificador que o autor põe para dizer que o projeto parou. */
    public static final String INACTIVE = "Development Status :: 7 - Inactive";
}
