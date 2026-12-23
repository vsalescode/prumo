package dev.prumo.integration;

import java.net.URI;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Histórico de um pacote no PyPI, pela API JSON ({@code /pypi/{nome}/json}). */
@Component
public class PypiClient {

    /** Nome de projeto válido no PyPI (PEP 508). */
    private static final Pattern PROJECT_NAME = Pattern.compile("[A-Za-z0-9]([A-Za-z0-9._\\-]*[A-Za-z0-9])?");

    private final RestClient rest;
    private final String baseUrl;
    private final ResilientCaller caller;

    public PypiClient(RestClient.Builder builder, IntegrationProperties properties, ResilientCaller caller) {
        this.rest = builder.build();
        this.baseUrl = properties.pypiUrl();
        this.caller = caller;
    }

    /** Nome de projeto que o PyPI aceita. */
    public static boolean isValidName(String name) {
        return name != null && PROJECT_NAME.matcher(name).matches();
    }

    /** @return vazio se o pacote não existe, o que no PyPI quase sempre quer dizer que o malware já foi apagado */
    @Cacheable(cacheNames = CacheNames.PYPI_HISTORY, key = "#name")
    public Optional<PackageHistory> history(String name) {
        if (!isValidName(name)) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/pypi/" + name + "/json");
        return caller.call(ExternalService.PYPI, () -> JsonStream.get(rest, uri, HistoryReader::pypi));
    }

    /**
     * Histórico, versão atual, retirada ou inatividade e link do código-fonte, numa leitura só do JSON do projeto.
     *
     * @return vazio se o projeto não existe
     */
    @Cacheable(cacheNames = CacheNames.PYPI_PROJECT, key = "#name")
    public Optional<PypiProject> project(String name) {
        if (!isValidName(name)) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/pypi/" + name + "/json");
        return caller.call(ExternalService.PYPI_CHECK, () -> JsonStream.get(rest, uri, HistoryReader::pypiProject));
    }
}
