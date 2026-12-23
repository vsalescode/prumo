package dev.prumo.integration;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
 *
 * <p>A verificação de pacotes usa outra consulta, só pelo nome, que procura malware em qualquer versão
 * ({@link #malware}).
 */
@Component
public class OsvClient {

    /** Limite do OSV é 1000 consultas por lote; fica uma folga. */
    static final int BATCH_SIZE = 500;
    /** Páginas do {@code /v1/query} lidas por pacote; passar disso é falha, não resposta parcial. */
    static final int MAX_QUERY_PAGES = 5;
    private static final Set<String> MALWARE_ECOSYSTEMS = Set.of("npm", "PyPI");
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

    /**
     * Registros de código malicioso de um pacote, em qualquer versão, pelo {@code /v1/query} sem versão, que já traz
     * cada registro completo.
     *
     * <p>Conta como malware o registro {@code MAL-} do OpenSSF e o GHSA marcado com CWE-506 (código malicioso
     * embutido), que é como o GitHub registrou os sequestros antigos, como o do {@code ua-parser-js}, sem {@code MAL-}
     * correspondente. Registros retirados ({@code withdrawn}) ficam de fora.
     *
     * @param osvEcosystem {@code npm} ou {@code PyPI}
     * @return lista vazia quando o OSV não conhece malware no pacote, inclusive quando não conhece o pacote
     */
    @Cacheable(cacheNames = CacheNames.OSV_MALWARE, key = "#osvEcosystem + '|' + #name")
    public List<MalwareReport> malware(String osvEcosystem, String name) {
        if (!MALWARE_ECOSYSTEMS.contains(osvEcosystem) || name == null || name.isBlank()) {
            throw new IllegalArgumentException("consulta de malware inválida: " + osvEcosystem + " " + name);
        }
        return caller.call(ExternalService.OSV_CHECK, () -> queryMalware(osvEcosystem, name));
    }

    private List<MalwareReport> queryMalware(String ecosystem, String name) {
        List<MalwareReport> reports = new ArrayList<>();
        String pageToken = "";
        for (int page = 0; page < MAX_QUERY_PAGES; page++) {
            Map<String, Object> body = new HashMap<>();
            body.put("package", Map.of("name", name, "ecosystem", ecosystem));
            if (!pageToken.isEmpty()) {
                body.put("page_token", pageToken);
            }
            JsonNode response = rest.post()
                    .uri(URI.create(baseUrl + "/v1/query"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            if (response == null || !response.isObject()) {
                throw new IllegalStateException("resposta do query fora do formato esperado");
            }
            for (JsonNode vuln : response.path("vulns")) {
                toMalwareReport(vuln, ecosystem, name).ifPresent(reports::add);
            }
            pageToken = response.path("next_page_token").asString("");
            if (pageToken.isEmpty()) {
                return List.copyOf(reports);
            }
        }
        // Parar no meio daria uma lista incompleta com cara de completa.
        throw new IllegalStateException("o OSV devolveu mais de " + MAX_QUERY_PAGES + " páginas para " + name);
    }

    /**
     * O registro como malware do pacote pedido, ou vazio se ele não é de malware. Só contam as entradas de
     * {@code affected} desse pacote: o registro do {@code event-stream} também traz o {@code flatmap-stream} com todas
     * as versões, e isso não condena o {@code event-stream} inteiro.
     */
    static Optional<MalwareReport> toMalwareReport(JsonNode vuln, String ecosystem, String name) {
        String id = vuln.path("id").asString("");
        if (vuln.hasNonNull("withdrawn") || !isMalware(id, vuln)) {
            return Optional.empty();
        }
        boolean matched = false;
        boolean allVersions = false;
        boolean openEnded = false;
        Set<String> versions = new LinkedHashSet<>();
        for (JsonNode affected : vuln.path("affected")) {
            JsonNode pkg = affected.path("package");
            if (!ecosystem.equals(pkg.path("ecosystem").asString(""))
                    || !samePackage(ecosystem, name, pkg.path("name").asString(""))) {
                continue;
            }
            matched = true;
            affected.path("versions").forEach(v -> versions.add(v.asString()));
            for (JsonNode range : affected.path("ranges")) {
                boolean open = isOpenEnded(range);
                openEnded |= open;
                allVersions |= open && startsAtZero(range);
            }
            // Sem faixa nem lista, o registro não restringe versão nenhuma.
            if (affected.path("versions").isEmpty() && affected.path("ranges").isEmpty()) {
                allVersions = true;
                openEnded = true;
            }
        }
        if (!matched) {
            return Optional.empty();
        }
        return Optional.of(new MalwareReport(id, summary(vuln), allVersions, openEnded, List.copyOf(versions)));
    }

    private static boolean isMalware(String id, JsonNode vuln) {
        if (id.startsWith("MAL-")) {
            return true;
        }
        for (JsonNode cwe : vuln.path("database_specific").path("cwe_ids")) {
            if ("CWE-506".equals(cwe.asString())) {
                return true;
            }
        }
        return false;
    }

    /** Faixa sem fim: nenhuma versão de correção, última afetada ou limite. */
    private static boolean isOpenEnded(JsonNode range) {
        for (JsonNode event : range.path("events")) {
            if (event.has("fixed") || event.has("last_affected") || event.has("limit")) {
                return false;
            }
        }
        return true;
    }

    private static boolean startsAtZero(JsonNode range) {
        for (JsonNode event : range.path("events")) {
            if ("0".equals(event.path("introduced").asString(""))) {
                return true;
            }
        }
        return false;
    }

    /** No PyPI o OSV casa nomes pela PEP 503 ({@code Typing_Extensions} é {@code typing-extensions}). */
    private static boolean samePackage(String ecosystem, String asked, String found) {
        if (!"PyPI".equals(ecosystem)) {
            return asked.equals(found);
        }
        return pep503(asked).equals(pep503(found));
    }

    private static String pep503(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[-_.]+", "-");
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
