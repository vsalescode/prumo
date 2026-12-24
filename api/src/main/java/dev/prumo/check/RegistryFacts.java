package dev.prumo.check;

import java.time.Instant;
import java.util.List;

/**
 * O que o registro diz de um pacote que existe ou existiu, no mesmo formato para npm e PyPI.
 *
 * @param latestVersion   versão que a instalação pega hoje, ou {@code null} se o pacote foi despublicado
 * @param firstPublished  primeira publicação, ou {@code null} se o registro não informa
 * @param versions        quantas versões o registro conhece; no npm entram as despublicadas
 * @param unpublished     o npm tirou todas as versões do ar e guarda só o histórico
 * @param deprecation     aviso de descontinuado (npm) ou de retirada e inatividade (PyPI), ou {@code null}
 * @param installScripts  scripts que o {@code npm install} roda sozinho; vazio no PyPI, que não informa isso
 * @param repository      link {@code https} do código-fonte, ou {@code null}
 * @param weeklyDownloads downloads da última semana no npm. {@code null} no PyPI, que não informa, e no npm quando a API
 *                        de downloads não tem contagem, o que acontece com pacote recém-publicado e com spam que o npm
 *                        deixou de contar
 * @param downloadsUnavailable a API de downloads do npm não respondeu; aí {@code weeklyDownloads} é nulo sem querer dizer
 *                        pouco uso
 */
public record RegistryFacts(
        String latestVersion,
        Instant firstPublished,
        int versions,
        boolean unpublished,
        String deprecation,
        List<String> installScripts,
        String repository,
        Long weeklyDownloads,
        boolean downloadsUnavailable) {

    /** Versão que o npm publica no lugar de um pacote que ele tirou do ar por ser malicioso. */
    public static final String NPM_SECURITY_HOLDER = "0.0.1-security";

    public RegistryFacts {
        installScripts = List.copyOf(installScripts);
    }

    /** Fatos com a contagem de downloads respondida, ou sem contagem por não se aplicar. */
    public RegistryFacts(String latestVersion, Instant firstPublished, int versions, boolean unpublished,
                         String deprecation, List<String> installScripts, String repository, Long weeklyDownloads) {
        this(latestVersion, firstPublished, versions, unpublished, deprecation, installScripts, repository,
                weeklyDownloads, false);
    }

    /** O npm trocou o pacote pelo marcador de segurança, que é o que ele faz com malware. */
    public boolean securityHolder() {
        return NPM_SECURITY_HOLDER.equals(latestVersion);
    }
}
