package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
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
}
