package dev.prumo.integration;

import java.util.List;

/**
 * O que o manifesto da última versão de um pacote do npm diz sobre ele.
 *
 * @param version        versão da tag {@code latest}
 * @param deprecation    mensagem de {@code npm deprecate}, ou {@code null} se o pacote não foi descontinuado
 * @param installScripts scripts que o {@code npm install} roda sozinho ({@code preinstall}, {@code install},
 *                       {@code postinstall}), na ordem em que rodam
 * @param repository     link {@code https} do código-fonte, ou {@code null} se o pacote não declara um válido
 */
public record NpmManifest(String version, String deprecation, List<String> installScripts, String repository) {

    public NpmManifest {
        installScripts = List.copyOf(installScripts);
    }
}
