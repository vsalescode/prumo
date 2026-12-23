package dev.prumo.integration;

import java.io.InputStream;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lê o histórico de um pacote direto do stream, sem montar o documento na memória.
 *
 * <p>O documento de um pacote grande passa de vários MB (todas as versões, com o package.json de cada uma no
 * npm e os arquivos de cada uma no PyPI). O parser percorre a resposta e guarda só a primeira publicação e a
 * contagem de versões; o resto é pulado.
 */
final class HistoryReader {

    /** O {@code info} do PyPI é lido como árvore no meio do documento, então o resto depois dele não é erro. */
    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    /** Nomes de link de projeto do PyPI que apontam o código-fonte, sem espaço, hífen ou sublinhado. */
    private static final Set<String> SOURCE_LABELS =
            Set.of("source", "sourcecode", "repository", "repo", "code", "git", "github", "gitlab");

    /**
     * Links que apontam para um host de código mas não são o código: patrocínio, issues, notas de versão. Ficam fora
     * da escolha por host, para o link "código-fonte" não levar à página de patrocínio do autor.
     */
    private static final Pattern NOT_SOURCE = Pattern.compile("fund|sponsor|donat|issue|tracker|bug|change|release|news|doc");

    private HistoryReader() {
    }

    /** Documento do npm registry: o objeto {@code time} tem {@code created}, {@code modified} e uma chave por versão. */
    static PackageHistory npm(InputStream body) {
        try (JsonParser parser = JSON.createParser(body)) {
            enterTopLevelObject(parser, "time");
            Instant created = null;
            int versions = 0;
            while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                String key = parser.currentName();
                parser.nextToken();
                switch (key) {
                    case "created" -> created = instant(parser.getValueAsString());
                    case "modified", "unpublished" -> parser.skipChildren();
                    default -> {
                        versions++;
                        parser.skipChildren();
                    }
                }
            }
            return new PackageHistory(created, versions);
        }
    }

    /** JSON do PyPI: {@code releases} tem uma chave por versão, com a lista de arquivos e a data de cada um. */
    static PackageHistory pypi(InputStream body) {
        try (JsonParser parser = JSON.createParser(body)) {
            enterTopLevelObject(parser, "releases");
            return releases(parser);
        }
    }

    /**
     * JSON do PyPI inteiro: o {@code info} (versão atual, retirada, links e classificadores) e o histórico de
     * {@code releases}, em qualquer ordem. O {@code info} é pequeno perto das versões e vira árvore; o resto é pulado.
     */
    static PypiProject pypiProject(InputStream body) {
        try (JsonParser parser = JSON.createParser(body)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                throw new IllegalStateException("documento do PyPI não é um objeto");
            }
            JsonNode info = null;
            PackageHistory history = null;
            while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                String key = parser.currentName();
                JsonToken value = parser.nextToken();
                if ("info".equals(key) && value == JsonToken.START_OBJECT) {
                    info = JSON.readTree(parser);
                } else if ("releases".equals(key) && value == JsonToken.START_OBJECT) {
                    history = releases(parser);
                } else {
                    parser.skipChildren();
                }
            }
            if (info == null || history == null) {
                throw new IllegalStateException("documento do PyPI sem info ou releases");
            }
            JsonNode version = info.get("version");
            if (version == null || !version.isString()) {
                throw new IllegalStateException("documento do PyPI sem info.version");
            }
            return new PypiProject(history, version.asString(), pypiDeprecation(info), pypiRepository(info));
        }
    }

    /** A versão atual retirada ({@code yanked}) vem antes da marca de projeto inativo, porque traz o motivo. */
    private static String pypiDeprecation(JsonNode info) {
        if (info.path("yanked").asBoolean(false)) {
            String reason = info.path("yanked_reason").asString("");
            return reason.isBlank() ? "yanked" : reason;
        }
        for (JsonNode classifier : info.path("classifiers")) {
            if (PypiProject.INACTIVE.equals(classifier.asString(""))) {
                return PypiProject.INACTIVE;
            }
        }
        return null;
    }

    /**
     * Um projeto declara vários links com nomes livres. Vale primeiro o que tem nome de código-fonte, depois qualquer
     * link para um host de código conhecido, e por último a {@code home_page}, se ela for um host de código.
     */
    private static String pypiRepository(JsonNode info) {
        JsonNode urls = info.path("project_urls");
        String onCodeHost = null;
        for (var entry : urls.properties()) {
            String url = entry.getValue().asString("");
            String label = entry.getKey().toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-]", "");
            if (SOURCE_LABELS.contains(label) && RepositoryUrl.normalize(url) != null) {
                return RepositoryUrl.normalize(url);
            }
            if (onCodeHost == null && RepositoryUrl.isCodeHost(url) && !NOT_SOURCE.matcher(label).find()
                    && !url.contains("/sponsors/")) {
                onCodeHost = RepositoryUrl.normalize(url);
            }
        }
        if (onCodeHost != null) {
            return onCodeHost;
        }
        String home = info.path("home_page").asString("");
        return RepositoryUrl.isCodeHost(home) ? RepositoryUrl.normalize(home) : null;
    }

    /** Lê o objeto {@code releases}, já aberto: uma chave por versão, com os arquivos e a data de envio de cada um. */
    private static PackageHistory releases(JsonParser parser) {
        Instant first = null;
        int versions = 0;
        while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
            versions++;
            if (parser.nextToken() != JsonToken.START_ARRAY) {
                parser.skipChildren();
                continue;
            }
            while (parser.nextToken() == JsonToken.START_OBJECT) {
                while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                    String key = parser.currentName();
                    parser.nextToken();
                    if ("upload_time_iso_8601".equals(key)) {
                        Instant uploaded = instant(parser.getValueAsString());
                        if (uploaded != null && (first == null || uploaded.isBefore(first))) {
                            first = uploaded;
                        }
                    } else {
                        parser.skipChildren();
                    }
                }
            }
        }
        return new PackageHistory(first, versions);
    }

    /**
     * Avança até o valor da chave de primeiro nível pedida, que precisa ser um objeto. Sem ela, o documento não é o
     * que se esperava, e isso é falha: tratar como "sem histórico" classificaria o pacote sem ter conferido nada.
     */
    private static void enterTopLevelObject(JsonParser parser, String name) {
        if (parser.nextToken() == JsonToken.START_OBJECT) {
            while (parser.nextToken() == JsonToken.PROPERTY_NAME) {
                String key = parser.currentName();
                JsonToken value = parser.nextToken();
                if (name.equals(key) && value == JsonToken.START_OBJECT) {
                    return;
                }
                parser.skipChildren();
            }
        }
        throw new IllegalStateException("documento do registro sem o objeto " + name);
    }

    /** Data no formato ISO 8601, ou {@code null} quando falta ou não dá para ler. */
    static Instant instant(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
