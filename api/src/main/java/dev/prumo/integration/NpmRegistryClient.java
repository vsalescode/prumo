package dev.prumo.integration;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/** Versão mais recente ({@code latest}), manifesto e histórico de um pacote no npm registry. */
@Component
public class NpmRegistryClient {

    private static final Pattern PACKAGE_NAME = Pattern.compile(
            "(@[a-z0-9][a-z0-9._~\\-]*/)?[a-z0-9][a-z0-9._~\\-]*", Pattern.CASE_INSENSITIVE);

    /** Scripts que o npm roda sozinho na instalação, na ordem em que rodam. */
    private static final List<String> INSTALL_SCRIPTS = List.of("preinstall", "install", "postinstall");

    /** Texto de {@link NpmManifest#deprecation()} quando o manifesto marca {@code "deprecated": true} sem mensagem. */
    public static final String DEPRECATED_WITHOUT_MESSAGE = "(sem mensagem)";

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
        if (!isValidName(packageName)) {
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
     * Manifesto da última versão: se o pacote foi descontinuado, que scripts rodam na instalação e onde está o código.
     *
     * @return vazio se o pacote não existe
     */
    @Cacheable(cacheNames = CacheNames.NPM_MANIFEST, key = "#packageName")
    public Optional<NpmManifest> latestManifest(String packageName) {
        if (!isValidName(packageName)) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/" + packageName.replace("/", "%2F") + "/latest");
        return caller.call(ExternalService.NPM_CHECK, () -> {
            try {
                JsonNode body = rest.get().uri(uri).retrieve().body(JsonNode.class);
                return Optional.of(manifest(body));
            } catch (HttpClientErrorException.NotFound e) {
                return Optional.<NpmManifest>empty();
            }
        });
    }

    static NpmManifest manifest(JsonNode body) {
        JsonNode version = body == null ? null : body.get("version");
        if (version == null || !version.isString()) {
            throw new IllegalStateException("manifesto do npm sem o campo version");
        }
        JsonNode deprecated = body.get("deprecated");
        String deprecation = null;
        if (deprecated != null && deprecated.isString() && !deprecated.asString().isBlank()) {
            deprecation = deprecated.asString();
        } else if (deprecated != null && deprecated.isBoolean() && deprecated.asBoolean()) {
            // Manifesto antigo ou escrito à mão marca só "true", sem mensagem.
            deprecation = DEPRECATED_WITHOUT_MESSAGE;
        }
        List<String> scripts = new ArrayList<>();
        JsonNode declared = body.get("scripts");
        for (String name : INSTALL_SCRIPTS) {
            JsonNode script = declared == null ? null : declared.get(name);
            if (script != null && script.isString() && !script.asString().isBlank()) {
                scripts.add(name);
            }
        }
        // Com binding.gyp e sem install nem preinstall, o npm roda "node-gyp rebuild" sozinho e marca gypfile.
        JsonNode gypfile = body.get("gypfile");
        if (gypfile != null && gypfile.asBoolean(false) && !scripts.contains("install")
                && !scripts.contains("preinstall")) {
            scripts.add(0, "install");
        }
        return new NpmManifest(version.asString(), deprecation, scripts, repository(body.get("repository")));
    }

    /** O campo {@code repository} pode ser um texto ou um objeto com {@code url}. */
    private static String repository(JsonNode repository) {
        if (repository == null) {
            return null;
        }
        if (repository.isString()) {
            return RepositoryUrl.normalize(repository.asString());
        }
        JsonNode url = repository.get("url");
        return url != null && url.isString() ? RepositoryUrl.normalize(url.asString()) : null;
    }

    /** Nome que o registro do npm aceita, com escopo ou sem. */
    public static boolean isValidName(String packageName) {
        return packageName != null && PACKAGE_NAME.matcher(packageName).matches();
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
        return fetchHistory(packageName, ExternalService.NPM_HISTORY);
    }

    /**
     * O mesmo {@link #history}, para a verificação de pacotes: divide o cache com as abas de alertas, mas usa o
     * circuito da verificação, para que falhas de um lado não suspendam o outro.
     */
    @Cacheable(cacheNames = CacheNames.NPM_HISTORY, key = "#packageName")
    public Optional<PackageHistory> checkHistory(String packageName) {
        return fetchHistory(packageName, ExternalService.NPM_CHECK);
    }

    private Optional<PackageHistory> fetchHistory(String packageName, ExternalService service) {
        if (!isValidName(packageName)) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/" + packageName.replace("/", "%2F"));
        return caller.call(service, () -> JsonStream.get(rest, uri, HistoryReader::npm));
    }
}
