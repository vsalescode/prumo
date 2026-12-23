package dev.prumo.integration;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;

/**
 * Alertas mais recentes do <a href="https://docs.github.com/en/rest/security-advisories/global-advisories">GitHub
 * Advisory Database</a>, por tipo e ecossistema, do mais novo para o mais antigo (docs/adr/0009).
 *
 * <p>Uma chamada traz até 100 alertas completos. Sem token, a API aceita 60 chamadas por hora por IP; o Prumo
 * faz poucas, porque só a atualização agendada das abas chama este cliente.
 */
@Component
public class GitHubAdvisoryClient {

    static final int PAGE_SIZE = 100;
    static final int MAX_DESCRIPTION = 1500;
    /** O link do alerta vai para um href no front: só passa o que aponta para o próprio GitHub. */
    private static final String ADVISORY_URL_PREFIX = "https://github.com/";
    private static final Pattern ECOSYSTEM = Pattern.compile("[a-z]+");

    /** Tipo de alerta na API do GitHub. */
    public enum Type {
        /** Pacote malicioso. */
        MALWARE("malware"),
        /** Vulnerabilidade revisada pela equipe do GitHub. */
        REVIEWED("reviewed");

        private final String param;

        Type(String param) {
            this.param = param;
        }
    }

    private final RestClient rest;
    private final String baseUrl;
    private final ResilientCaller caller;

    public GitHubAdvisoryClient(RestClient.Builder builder, IntegrationProperties properties, ResilientCaller caller) {
        RestClient.Builder configured = builder.clone()
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        String token = properties.githubToken();
        if (token != null && !token.isBlank()) {
            configured.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token.strip());
        }
        this.rest = configured.build();
        this.baseUrl = properties.githubApiUrl();
        this.caller = caller;
    }

    /**
     * @param ecosystem nome do ecossistema no GitHub: {@code npm}, {@code maven} ou {@code pip}
     * @return os alertas mais recentes, sem os retirados
     */
    public List<Advisory> recent(Type type, String ecosystem) {
        if (ecosystem == null || !ECOSYSTEM.matcher(ecosystem).matches()) {
            throw new IllegalArgumentException("ecossistema inválido: " + ecosystem);
        }
        URI uri = URI.create(baseUrl + "/advisories?type=" + type.param + "&ecosystem=" + ecosystem
                + "&sort=published&direction=desc&per_page=" + PAGE_SIZE);
        return caller.call(ExternalService.GITHUB_ADVISORIES, () -> {
            JsonNode body = rest.get().uri(uri).retrieve().body(JsonNode.class);
            if (body == null || !body.isArray()) {
                throw new IllegalStateException("resposta de /advisories fora do formato esperado");
            }
            List<Advisory> advisories = new ArrayList<>();
            for (JsonNode node : body) {
                if (text(node, "withdrawn_at") == null) {
                    advisories.add(toAdvisory(node));
                }
            }
            return List.copyOf(advisories);
        });
    }

    static Advisory toAdvisory(JsonNode node) {
        List<Advisory.AffectedPackage> packages = new ArrayList<>();
        for (JsonNode vulnerability : node.path("vulnerabilities")) {
            JsonNode pkg = vulnerability.path("package");
            String name = text(pkg, "name");
            if (name != null) {
                packages.add(new Advisory.AffectedPackage(text(pkg, "ecosystem"), name,
                        text(vulnerability, "vulnerable_version_range"), text(vulnerability, "first_patched_version")));
            }
        }
        return new Advisory(
                text(node, "ghsa_id"),
                text(node, "cve_id"),
                advisoryUrl(text(node, "html_url")),
                text(node, "summary"),
                truncate(text(node, "description")),
                Severity.from(text(node, "severity")),
                cvssScore(node.path("cvss_severities")),
                HistoryReader.instant(text(node, "published_at")),
                List.copyOf(packages));
    }

    private static String advisoryUrl(String url) {
        return url != null && url.startsWith(ADVISORY_URL_PREFIX) ? url : null;
    }

    private static Double cvssScore(JsonNode severities) {
        for (String version : List.of("cvss_v4", "cvss_v3")) {
            JsonNode score = severities.path(version).path("score");
            if (score.isNumber() && score.asDouble() > 0) {
                return score.asDouble();
            }
        }
        return null;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isString()) {
            return null;
        }
        String text = value.asString().strip();
        return text.isEmpty() ? null : text;
    }

    private static String truncate(String text) {
        if (text == null || text.length() <= MAX_DESCRIPTION) {
            return text;
        }
        return text.substring(0, MAX_DESCRIPTION - 3).strip() + "...";
    }
}
