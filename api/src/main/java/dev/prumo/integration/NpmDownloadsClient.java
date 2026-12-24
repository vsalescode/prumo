package dev.prumo.integration;

import java.net.URI;
import java.util.Optional;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/** Downloads da última semana de um pacote, pela API de downloads do npm ({@code /downloads/point/last-week}). */
@Component
public class NpmDownloadsClient {

    private final RestClient rest;
    private final String baseUrl;
    private final ResilientCaller caller;

    public NpmDownloadsClient(RestClient.Builder builder, IntegrationProperties properties, ResilientCaller caller) {
        this.rest = builder.build();
        this.baseUrl = properties.npmDownloadsUrl();
        this.caller = caller;
    }

    /**
     * @param packageName nome completo; o escopo vai sem codificar a barra, que é como essa API aceita
     * @return downloads de segunda a domingo da semana passada, ou vazio se a API não conhece o pacote. Vazio não prova
     *         que o pacote não existe: a contagem atrasa, e um pacote publicado há pouco também volta vazio.
     */
    @Cacheable(cacheNames = CacheNames.NPM_DOWNLOADS, key = "#packageName")
    public Optional<Long> lastWeek(String packageName) {
        if (!NpmRegistryClient.isValidName(packageName)) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/downloads/point/last-week/" + packageName);
        return caller.call(ExternalService.NPM_DOWNLOADS, () -> {
            try {
                JsonNode body = rest.get().uri(uri).retrieve().body(JsonNode.class);
                JsonNode downloads = body == null ? null : body.get("downloads");
                if (downloads == null || !downloads.canConvertToLong()) {
                    throw new IllegalStateException("resposta de downloads sem o campo downloads");
                }
                return Optional.of(downloads.asLong());
            } catch (HttpClientErrorException.NotFound e) {
                return Optional.<Long>empty();
            }
        });
    }
}
