package dev.prumo.integration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Endereços base dos serviços externos (configuráveis para testes e espelhos). */
@ConfigurationProperties("prumo.integrations")
public record IntegrationProperties(
        String mavenCentralUrl,
        String npmRegistryUrl,
        String osvUrl,
        String endOfLifeUrl) {
}
