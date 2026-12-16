package dev.prumo.integration;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import dev.prumo.manifest.Ecosystem;
import tools.jackson.databind.JsonNode;

/**
 * Vulnerabilidades conhecidas, pelo <a href="https://google.github.io/osv.dev/api/">OSV.dev</a>.
 *
 * <p>Primeiro uma consulta em lote ({@code querybatch}) diz quais vulnerabilidades afetam cada pacote e versão;
 * depois o detalhe de cada uma vem de {@code /v1/vulns/{id}}. As duas respostas ficam em cache: a do lote
 * por pacote e versão, então uma análise repetida só pergunta o que ainda não sabe.
 */
@Component
public class OsvClient {

    /** Limite do OSV é 1000 consultas por lote; fica uma folga. */
    static final int BATCH_SIZE = 500;
    private static final Pattern VULN_ID = Pattern.compile("[A-Za-z0-9._:\\-]+");

    private final RestClient rest;
    private final String baseUrl;
    private final ResilientCaller caller;
    private final Cache queryCache;

    public OsvClient(RestClient.Builder builder, IntegrationProperties properties, ResilientCaller caller,
                     CacheManager cacheManager) {
        this.rest = builder.build();
        this.baseUrl = properties.osvUrl();
        this.caller = caller;
        this.queryCache = cacheManager.getCache(CacheNames.OSV_QUERIES);
    }

    /** Pacote e versão exata a consultar. {@code name} no formato do OSV: {@code group:artifact} ou nome npm. */
    public record PackageVersion(Ecosystem ecosystem, String name, String version) {

        String cacheKey() {
            return ecosystem + "|" + name + "|" + version;
        }
    }

    /** IDs das vulnerabilidades que afetam cada consulta, na mesma ordem da lista recebida. */
    public List<List<String>> vulnerabilityIds(List<PackageVersion> queries) {
        Map<PackageVersion, List<String>> found = new HashMap<>();
        List<PackageVersion> missing = new ArrayList<>();
        for (PackageVersion query : queries) {
            List<String> cached = cached(query);
            if (cached != null) {
                found.put(query, cached);
            } else if (!missing.contains(query)) {
                missing.add(query);
            }
        }
        for (int start = 0; start < missing.size(); start += BATCH_SIZE) {
            List<PackageVersion> chunk = missing.subList(start, Math.min(start + BATCH_SIZE, missing.size()));
            List<List<String>> ids = caller.call(ExternalService.OSV, () -> queryBatch(chunk));
            for (int i = 0; i < chunk.size(); i++) {
                found.put(chunk.get(i), ids.get(i));
                if (queryCache != null) {
                    queryCache.put(chunk.get(i).cacheKey(), ids.get(i));
                }
            }
        }
        return queries.stream().map(found::get).toList();
    }

    @SuppressWarnings("unchecked")
    private List<String> cached(PackageVersion query) {
        Cache.ValueWrapper value = queryCache == null ? null : queryCache.get(query.cacheKey());
        return value == null ? null : (List<String>) value.get();
    }

    private List<List<String>> queryBatch(List<PackageVersion> chunk) {
        List<Map<String, Object>> body = chunk.stream()
                .map(q -> Map.<String, Object>of(
                        "package", Map.of("name", q.name(), "ecosystem", osvEcosystem(q.ecosystem())),
                        "version", q.version()))
                .toList();
        JsonNode response = rest.post()
                .uri(URI.create(baseUrl + "/v1/querybatch"))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("queries", body))
                .retrieve()
                .body(JsonNode.class);
        JsonNode results = response == null ? null : response.get("results");
        if (results == null || !results.isArray() || results.size() != chunk.size()) {
            throw new IllegalStateException("resposta do querybatch fora do formato esperado");
        }
        List<List<String>> ids = new ArrayList<>();
        for (JsonNode result : results) {
            List<String> resultIds = new ArrayList<>();
            for (JsonNode vuln : result.path("vulns")) {
                resultIds.add(vuln.path("id").asString());
            }
            ids.add(List.copyOf(resultIds));
        }
        return ids;
    }

    /** Detalhe de uma vulnerabilidade, ou vazio se o ID não existe. */
    @Cacheable(cacheNames = CacheNames.OSV_VULNERABILITIES, key = "#id")
    public Optional<Vulnerability> vulnerability(String id) {
        if (id == null || !VULN_ID.matcher(id).matches()) {
            return Optional.empty();
        }
        URI uri = URI.create(baseUrl + "/v1/vulns/" + id);
        return caller.call(ExternalService.OSV, () -> {
            try {
                JsonNode body = rest.get().uri(uri).retrieve().body(JsonNode.class);
                return body == null ? Optional.<Vulnerability>empty() : Optional.of(toVulnerability(body));
            } catch (HttpClientErrorException.NotFound e) {
                return Optional.empty();
            }
        });
    }

    static Vulnerability toVulnerability(JsonNode node) {
        List<String> aliases = new ArrayList<>();
        node.path("aliases").forEach(a -> aliases.add(a.asString()));

        List<Vulnerability.AffectedRange> ranges = new ArrayList<>();
        for (JsonNode affected : node.path("affected")) {
            Ecosystem ecosystem = fromOsvEcosystem(affected.path("package").path("ecosystem").asString(""));
            String name = affected.path("package").path("name").asString("");
            if (ecosystem == null || name.isEmpty()) {
                continue;
            }
            for (JsonNode range : affected.path("ranges")) {
                String type = range.path("type").asString("");
                if (!"ECOSYSTEM".equals(type) && !"SEMVER".equals(type)) {
                    continue; // GIT usa hashes de commit, não versões
                }
                String introduced = null;
                for (JsonNode event : range.path("events")) {
                    if (event.has("introduced")) {
                        introduced = event.get("introduced").asString();
                    } else if (event.has("fixed")) {
                        ranges.add(new Vulnerability.AffectedRange(
                                ecosystem, name, introduced, event.get("fixed").asString()));
                        introduced = null;
                    }
                }
                if (introduced != null) {
                    ranges.add(new Vulnerability.AffectedRange(ecosystem, name, introduced, null));
                }
            }
        }
        return new Vulnerability(
                node.path("id").asString(),
                summary(node),
                List.copyOf(aliases),
                Severity.from(node.path("database_specific").path("severity").asString(null)),
                List.copyOf(ranges));
    }

    private static String summary(JsonNode node) {
        String summary = node.path("summary").asString("").strip();
        if (!summary.isEmpty()) {
            return summary;
        }
        String details = node.path("details").asString("").strip();
        if (details.isEmpty()) {
            return null;
        }
        String firstLine = details.lines().findFirst().orElse("");
        return firstLine.length() > 200 ? firstLine.substring(0, 197) + "..." : firstLine;
    }

    static String osvEcosystem(Ecosystem ecosystem) {
        return switch (ecosystem) {
            case MAVEN -> "Maven";
            case NPM -> "npm";
        };
    }

    private static Ecosystem fromOsvEcosystem(String text) {
        return switch (text) {
            case "Maven" -> Ecosystem.MAVEN;
            case "npm" -> Ecosystem.NPM;
            default -> null;
        };
    }
}
