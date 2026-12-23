package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;
import dev.prumo.integration.OsvClient.PackageVersion;
import dev.prumo.manifest.Ecosystem;

class OsvClientTest {

    private static final PackageVersion LOG4J =
            new PackageVersion(Ecosystem.MAVEN, "org.apache.logging.log4j:log4j-core", "2.14.1");
    private static final PackageVersion GUAVA =
            new PackageVersion(Ecosystem.MAVEN, "com.google.guava:guava", "33.4.0-jre");

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final OsvClient client = new OsvClient(builder, TestIntegrations.properties(),
            TestIntegrations.caller(), new ConcurrentMapCacheManager(CacheNames.OSV_QUERIES));

    @Test
    void batchQueryReturnsIdsInTheSameOrder() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/querybatch"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.queries[0].package.name").value("org.apache.logging.log4j:log4j-core"))
                .andExpect(jsonPath("$.queries[0].package.ecosystem").value("Maven"))
                .andExpect(jsonPath("$.queries[0].version").value("2.14.1"))
                .andRespond(withSuccess(Fixtures.read("external/osv-querybatch.json"), MediaType.APPLICATION_JSON));

        List<List<String>> ids = client.vulnerabilityIds(List.of(LOG4J, GUAVA));

        assertThat(ids).hasSize(2);
        assertThat(ids.get(0)).hasSize(8).contains("GHSA-jfh8-c2jp-5v3q");
        assertThat(ids.get(1)).hasSize(1);
    }

    @Test
    void repeatedQueriesComeFromTheCache() {
        server.expect(once(), requestTo(TestIntegrations.OSV + "/v1/querybatch"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andRespond(withSuccess(Fixtures.read("external/osv-querybatch.json"), MediaType.APPLICATION_JSON));

        client.vulnerabilityIds(List.of(LOG4J, GUAVA));
        List<List<String>> again = client.vulnerabilityIds(List.of(GUAVA, LOG4J));

        assertThat(again.get(1)).contains("GHSA-jfh8-c2jp-5v3q");
        server.verify();
    }

    @Test
    void readsVulnerabilityDetailsFromRealRecord() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/vulns/GHSA-jfh8-c2jp-5v3q")).andRespond(
                withSuccess(Fixtures.read("external/osv-GHSA-jfh8-c2jp-5v3q.json"), MediaType.APPLICATION_JSON));

        Vulnerability log4shell = client.vulnerability("GHSA-jfh8-c2jp-5v3q").orElseThrow();

        assertThat(log4shell.summary()).isEqualTo("Remote code injection in Log4j");
        assertThat(log4shell.severity()).isEqualTo(Severity.CRITICAL);
        assertThat(log4shell.aliases()).containsExactly("CVE-2021-44228");
        assertThat(log4shell.fixedIn(Ecosystem.MAVEN, "org.apache.logging.log4j:log4j-core", "2.14.1"))
                .contains("2.15.0");
        assertThat(log4shell.fixedIn(Ecosystem.MAVEN, "org.apache.logging.log4j:log4j-core", "2.10.0"))
                .contains("2.12.2");
    }

    @Test
    void invalidIdIsNotRequested() {
        assertThat(client.vulnerability("../admin")).isEmpty();
        server.verify();
    }

    @Test
    void malwareInOneVersionOfAnOldPackageNamesThatVersion() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.package.name").value("pymilvus"))
                .andExpect(jsonPath("$.package.ecosystem").value("PyPI"))
                .andExpect(jsonPath("$.version").doesNotExist())
                .andRespond(withSuccess(Fixtures.read("external/osv-query-pymilvus.json"), MediaType.APPLICATION_JSON));

        assertThat(client.malware("PyPI", "pymilvus")).containsExactly(new MalwareReport(
                "MAL-2026-22228", "Malicious code in pymilvus (PyPI)", false, false, List.of("3.0.6")));
    }

    @Test
    void openRangeFromZeroCoversEveryVersion() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query")).andRespond(
                withSuccess(Fixtures.read("external/osv-query-orbitron-cli.json"), MediaType.APPLICATION_JSON));

        List<MalwareReport> reports = client.malware("npm", "orbitron-cli");

        assertThat(reports).singleElement().satisfies(r -> {
            assertThat(r.id()).isEqualTo("MAL-2026-16012");
            assertThat(r.allVersions()).isTrue();
        });
    }

    @Test
    void hijackRecordedOnlyAsGhsaCountsByItsCwe() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query")).andRespond(
                withSuccess(Fixtures.read("external/osv-query-ua-parser-js.json"), MediaType.APPLICATION_JSON));

        List<MalwareReport> reports = client.malware("npm", "ua-parser-js");

        // As outras cinco são ReDoS: vulnerabilidade, não malware.
        assertThat(reports).singleElement().satisfies(r -> {
            assertThat(r.id()).isEqualTo("GHSA-pjwm-rvh2-c87w");
            assertThat(r.allVersions()).isFalse();
            assertThat(r.openEnded()).isFalse();
            assertThat(r.versions()).containsExactly("0.7.29", "0.8.0", "1.0.0");
        });
    }

    @Test
    void anotherPackageInTheSameRecordDoesNotCondemnTheAskedOne() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query")).andRespond(
                withSuccess(Fixtures.read("external/osv-query-event-stream.json"), MediaType.APPLICATION_JSON));

        List<MalwareReport> reports = client.malware("npm", "event-stream");

        // O registro também traz o flatmap-stream, com todas as versões.
        assertThat(reports).singleElement().satisfies(r -> {
            assertThat(r.allVersions()).isFalse();
            assertThat(r.versions()).containsExactly("3.3.6");
        });
    }

    @Test
    void openRangeThatStartsLaterCanCoverTodaysVersion() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query")).andRespond(withSuccess("""
                {"vulns": [{"id": "MAL-3", "affected": [{"package": {"name": "x-y", "ecosystem": "npm"},
                  "ranges": [{"type": "SEMVER", "events": [{"introduced": "2.0.0"}]}]}]}]}""",
                MediaType.APPLICATION_JSON));

        assertThat(client.malware("npm", "x-y")).containsExactly(new MalwareReport("MAL-3", null, false, true, List.of()));
    }

    @Test
    void closedRangeWithoutVersionListIsKeptWithItsId() {
        // Como os GHSA sem lista de versões: o registro não some só porque não enumera as versões.
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query")).andRespond(withSuccess("""
                {"vulns": [{"id": "GHSA-x", "database_specific": {"cwe_ids": ["CWE-506"]},
                  "affected": [{"package": {"name": "x-y", "ecosystem": "npm"},
                  "ranges": [{"type": "SEMVER", "events": [{"introduced": "0.7.29"}, {"fixed": "0.7.30"}]}]}]}]}""",
                MediaType.APPLICATION_JSON));

        assertThat(client.malware("npm", "x-y")).containsExactly(new MalwareReport("GHSA-x", null, false, false, List.of()));
    }

    @Test
    void unknownPackageHasNoMalware() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(client.malware("npm", "left-pad")).isEmpty();
    }

    @Test
    void withdrawnRecordIsIgnoredAndPypiNamesMatchByPep503() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query")).andRespond(withSuccess("""
                {"vulns": [
                  {"id": "MAL-1", "withdrawn": "2026-01-01T00:00:00Z",
                   "affected": [{"package": {"name": "some-lib", "ecosystem": "PyPI"}}]},
                  {"id": "MAL-2",
                   "affected": [{"package": {"name": "Some_Lib", "ecosystem": "PyPI"}}]}
                ]}""", MediaType.APPLICATION_JSON));

        List<MalwareReport> reports = client.malware("PyPI", "some.lib");

        // Sem faixa nem lista de versões, o registro vale para o pacote todo.
        assertThat(reports).containsExactly(new MalwareReport("MAL-2", null, true, true, List.of()));
    }

    @Test
    void followsPagesUntilTheLast() {
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query"))
                .andExpect(jsonPath("$.page_token").doesNotExist())
                .andRespond(withSuccess("""
                        {"vulns": [{"id": "MAL-1", "affected": [{"package": {"name": "x-y", "ecosystem": "npm"}}]}],
                         "next_page_token": "p2"}""", MediaType.APPLICATION_JSON));
        server.expect(requestTo(TestIntegrations.OSV + "/v1/query"))
                .andExpect(jsonPath("$.page_token").value("p2"))
                .andRespond(withSuccess("""
                        {"vulns": [{"id": "MAL-2", "affected": [{"package": {"name": "x-y", "ecosystem": "npm"}}]}]}""",
                        MediaType.APPLICATION_JSON));

        assertThat(client.malware("npm", "x-y")).extracting(MalwareReport::id).containsExactly("MAL-1", "MAL-2");
        server.verify();
    }

    @Test
    void tooManyPagesIsAFailureNotAPartialAnswer() {
        server.expect(times(OsvClient.MAX_QUERY_PAGES), requestTo(TestIntegrations.OSV + "/v1/query"))
                .andRespond(withSuccess("{\"next_page_token\": \"de novo\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.malware("npm", "x-y")).isInstanceOf(ExternalServiceException.class);
        server.verify();
    }

    @Test
    void ecosystemOutsideTheCheckIsRejectedBeforeAnyRequest() {
        assertThatThrownBy(() -> client.malware("Maven", "x:y")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.malware("npm", " ")).isInstanceOf(IllegalArgumentException.class);
        server.verify();
    }
}
