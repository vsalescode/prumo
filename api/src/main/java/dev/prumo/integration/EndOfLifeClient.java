package dev.prumo.integration;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/** Ciclos de suporte de um produto, pelo <a href="https://endoflife.date">endoflife.date</a>. */
@Component
public class EndOfLifeClient {

    private static final Pattern PRODUCT = Pattern.compile("[a-z0-9\\-]+");

    private final RestClient rest;
    private final String baseUrl;
    private final ResilientCaller caller;

    public EndOfLifeClient(RestClient.Builder builder, IntegrationProperties properties, ResilientCaller caller) {
        this.rest = builder.build();
        this.baseUrl = properties.endOfLifeUrl();
        this.caller = caller;
    }

    /** @param product identificador no endoflife.date, como {@code spring-boot} ou {@code react} */
    @Cacheable(cacheNames = CacheNames.END_OF_LIFE, key = "#product")
    public Optional<List<ReleaseCycle>> cycles(String product) {
        return fetch(ExternalService.END_OF_LIFE, product, false);
    }

    /**
     * Ciclos para o painel de versões. Não passa pelo cache, porque o painel guarda a própria cópia e cada
     * atualização precisa da resposta do momento, e usa circuito próprio, para falhas da atualização não
     * suspenderem a análise.
     *
     * @return vazio se o produto não existe no endoflife.date
     * @throws ExternalServiceException se o serviço falhar ou responder algo que não é a lista de ciclos
     */
    public Optional<List<ReleaseCycle>> releaseCycles(String product) {
        return fetch(ExternalService.END_OF_LIFE_RELEASES, product, true);
    }

    /** @param strict uma resposta que não é lista conta como falha; sem isso, como produto desconhecido */
    private Optional<List<ReleaseCycle>> fetch(ExternalService service, String product, boolean strict) {
        if (product == null || !PRODUCT.matcher(product).matches()) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/api/" + product + ".json");
        return caller.call(service, () -> {
            JsonNode body;
            try {
                body = rest.get().uri(uri).retrieve().body(JsonNode.class);
            } catch (HttpClientErrorException.NotFound e) {
                return Optional.empty();
            }
            if (body != null && body.isArray()) {
                return Optional.of(parse(body));
            }
            if (strict) {
                throw new ExternalServiceException(service, "resposta de " + uri + " sem a lista de ciclos", null);
            }
            return Optional.empty();
        });
    }

    /** Lê a resposta de {@code /api/{produto}.json}: um ciclo por item, do mais novo para o mais antigo. */
    public static List<ReleaseCycle> parse(JsonNode cycles) {
        List<ReleaseCycle> result = new ArrayList<>();
        for (JsonNode node : cycles) {
            JsonNode cycle = node.get("cycle");
            if (cycle == null || cycle.isNull()) {
                continue;
            }
            // "eol" e "lts" são uma data ou um booleano. No eol, true = já acabou e false = sem data prevista;
            // no lts, true = é LTS e uma data = vira LTS naquele dia. O support (fim do suporte ativo) também:
            // false = o suporte ativo já acabou, true = continua sem data prevista.
            JsonNode eol = node.path("eol");
            JsonNode lts = node.path("lts");
            JsonNode support = node.path("support");
            result.add(new ReleaseCycle(cycle.asString(),
                    eol.isBoolean() && eol.asBoolean(), dateOf(eol),
                    text(node.get("latest")),
                    dateOf(node.path("releaseDate")),
                    lts.isBoolean() && lts.asBoolean(), dateOf(lts),
                    dateOf(node.path("latestReleaseDate")),
                    dateOf(support), support.isBoolean() && !support.asBoolean()));
        }
        return List.copyOf(result);
    }

    private static String text(JsonNode node) {
        return node == null || node.isNull() ? null : node.asString();
    }

    private static LocalDate dateOf(JsonNode node) {
        return node.isString() ? date(node.asString()) : null;
    }

    private static LocalDate date(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
