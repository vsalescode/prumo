package dev.prumo.integration;

import java.net.URI;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/** Versão mais recente ({@code latest}) e histórico de um pacote no npm registry. */
@Component
public class NpmRegistryClient {

    private static final Pattern PACKAGE_NAME = Pattern.compile(
            "(@[a-z0-9][a-z0-9._~\\-]*/)?[a-z0-9][a-z0-9._~\\-]*", Pattern.CASE_INSENSITIVE);

    private final RestClient rest;
    private final String baseUrl;
    private final ResilientCaller caller;

    public NpmRegistryClient(RestClient.Builder builder, IntegrationProperties properties, ResilientCaller caller) {
        this.rest = builder.build();
        this.baseUrl = properties.npmRegistryUrl();
        this.caller = caller;
    }

    /**
     * @param packageName nome completo, com escopo se houver ({@code @types/node})
     * @return a versão da tag {@code latest}, ou vazio se o pacote não existe
     */
    @Cacheable(cacheNames = CacheNames.NPM_LATEST, key = "#packageName")
    public Optional<String> latestVersion(String packageName) {
        if (packageName == null || !PACKAGE_NAME.matcher(packageName).matches()) {
            return Optional.empty();
        }
        // "/latest" devolve só o manifesto da última versão, bem menor que o documento do pacote inteiro.
        URI uri = URI.create(baseUrl + "/" + packageName.replace("/", "%2F") + "/latest");
        return caller.call(ExternalService.NPM_REGISTRY, () -> {
            try {
                JsonNode body = rest.get().uri(uri).retrieve().body(JsonNode.class);
                JsonNode version = body == null ? null : body.get("version");
                return version != null && version.isString()
                        ? Optional.of(version.asString())
                        : Optional.<String>empty();
            } catch (HttpClientErrorException.NotFound e) {
                return Optional.empty();
            }
        });
    }

    /**
     * Primeira publicação e número de versões, pelo campo {@code time} do documento do pacote. O campo guarda
     * também as versões já despublicadas, então o histórico continua lá depois que o npm tira o malware do ar.
     * O documento é lido em streaming (ver {@link HistoryReader}).
     *
     * @return vazio se o pacote não existe
     */
    @Cacheable(cacheNames = CacheNames.NPM_HISTORY, key = "#packageName")
    public Optional<PackageHistory> history(String packageName) {
        if (packageName == null || !PACKAGE_NAME.matcher(packageName).matches()) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/" + packageName.replace("/", "%2F"));
        return caller.call(ExternalService.NPM_HISTORY, () -> JsonStream.get(rest, uri, HistoryReader::npm));
    }
}
