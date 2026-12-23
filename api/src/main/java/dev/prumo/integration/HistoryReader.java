package dev.prumo.integration;

import java.io.InputStream;
import java.time.Instant;
import java.time.format.DateTimeParseException;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lê o histórico de um pacote direto do stream, sem montar o documento na memória.
 *
 * <p>O documento de um pacote grande passa de vários MB (todas as versões, com o package.json de cada uma no
 * npm e os arquivos de cada uma no PyPI). O parser percorre a resposta e guarda só a primeira publicação e a
 * contagem de versões; o resto é pulado.
 */
final class HistoryReader {

    private static final JsonMapper JSON = JsonMapper.builder().build();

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
