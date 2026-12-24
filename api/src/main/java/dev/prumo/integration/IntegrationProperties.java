package dev.prumo.integration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Endereços base dos serviços externos (configuráveis para testes e espelhos).
 *
 * @param githubToken token opcional da API do GitHub. Sem ele o limite é de 60 requisições por hora por IP.
 */
@ConfigurationProperties("prumo.integrations")
public record IntegrationProperties(
        String mavenCentralUrl,
        String npmRegistryUrl,
        String npmDownloadsUrl,
        String pypiUrl,
        String osvUrl,
        String endOfLifeUrl,
        String githubApiUrl,
        String githubToken) {
}
