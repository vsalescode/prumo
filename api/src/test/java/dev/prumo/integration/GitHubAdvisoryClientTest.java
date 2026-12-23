package dev.prumo.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import dev.prumo.Fixtures;

class GitHubAdvisoryClientTest {

    private static final String MALWARE_PIP = TestIntegrations.GITHUB
            + "/advisories?type=malware&ecosystem=pip&sort=published&direction=desc&per_page=100";
    private static final String REVIEWED_PIP = TestIntegrations.GITHUB
            + "/advisories?type=reviewed&ecosystem=pip&sort=published&direction=desc&per_page=100";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    @Test
    void readsMalwareAdvisoriesFromRealResponse() {
        server.expect(requestTo(MALWARE_PIP))
                .andExpect(header("Accept", "application/vnd.github+json"))
                .andExpect(headerDoesNotExist("Authorization"))
                .andRespond(withSuccess(Fixtures.read("external/github-malware-pip.json"), MediaType.APPLICATION_JSON));

        List<Advisory> advisories = client(null).recent(GitHubAdvisoryClient.Type.MALWARE, "pip");

        assertThat(advisories).hasSize(3);
        Advisory pymilvus = advisories.getFirst();
        assertThat(pymilvus.id()).isEqualTo("GHSA-3qrm-jmpj-x547");
        assertThat(pymilvus.severity()).isEqualTo(Severity.CRITICAL);
        assertThat(pymilvus.cvssScore()).isNull();
        assertThat(pymilvus.publishedAt()).isEqualTo(Instant.parse("2026-12-22T12:30:47Z"));
        assertThat(pymilvus.url()).isEqualTo("https://github.com/advisories/GHSA-3qrm-jmpj-x547");
        assertThat(pymilvus.packages()).containsExactly(new Advisory.AffectedPackage("pip", "pymilvus", "= 3.0.6", null));
        server.verify();
    }

    @Test
    void readsVulnerabilityWithCvssAndPackagesOfEveryEcosystem() {
        server.expect(requestTo(REVIEWED_PIP)).andRespond(
                withSuccess(Fixtures.read("external/github-reviewed-pip.json"), MediaType.APPLICATION_JSON));

        List<Advisory> advisories = client(null).recent(GitHubAdvisoryClient.Type.REVIEWED, "pip");

        Advisory zeep = advisories.get(0);
        assertThat(zeep.cvssScore()).isEqualTo(8.7); // v4 quando existe
        Advisory snowflake = advisories.get(1);
        assertThat(snowflake.cveId()).isEqualTo("CVE-2026-86600");
        assertThat(snowflake.cvssScore()).isEqualTo(8.2); // v4 zerado cai para o v3
        assertThat(snowflake.packages()).extracting(Advisory.AffectedPackage::ecosystem)
                .contains("npm", "pip", "maven", "go");
        assertThat(snowflake.packages()).contains(new Advisory.AffectedPackage(
                "pip", "snowflake-connector-python", ">= 3.14.1, < 4.7.3", "4.7.3"));
    }

    @Test
    void sendsTheTokenWhenConfigured() {
        server.expect(requestTo(MALWARE_PIP))
                .andExpect(header("Authorization", "Bearer abc123"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(client(" abc123 ").recent(GitHubAdvisoryClient.Type.MALWARE, "pip")).isEmpty();
        server.verify();
    }

    @Test
    void skipsWithdrawnAdvisoriesAndCutsLongDescriptions() {
        String body = "[{\"ghsa_id\":\"GHSA-1\",\"withdrawn_at\":\"2026-12-01T00:00:00Z\",\"vulnerabilities\":[]},"
                + "{\"ghsa_id\":\"GHSA-2\",\"withdrawn_at\":null,\"description\":\"" + "a".repeat(5000)
                + "\",\"vulnerabilities\":[]}]";
        server.expect(requestTo(MALWARE_PIP)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        List<Advisory> advisories = client(null).recent(GitHubAdvisoryClient.Type.MALWARE, "pip");

        assertThat(advisories).extracting(Advisory::id).containsExactly("GHSA-2");
        assertThat(advisories.getFirst().description()).hasSize(GitHubAdvisoryClient.MAX_DESCRIPTION).endsWith("...");
    }

    @Test
    void dropsLinksThatDoNotPointToGitHub() {
        String body = "[{\"ghsa_id\":\"GHSA-1\",\"html_url\":\"javascript:alert(1)\",\"vulnerabilities\":[]},"
                + "{\"ghsa_id\":\"GHSA-2\",\"html_url\":\"https://github.com.evil.test/x\",\"vulnerabilities\":[]},"
                + "{\"ghsa_id\":\"GHSA-3\",\"html_url\":\"https://github.com/advisories/GHSA-3\",\"vulnerabilities\":[]}]";
        server.expect(requestTo(MALWARE_PIP)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        List<Advisory> advisories = client(null).recent(GitHubAdvisoryClient.Type.MALWARE, "pip");

        assertThat(advisories).extracting(Advisory::url)
                .containsExactly(null, null, "https://github.com/advisories/GHSA-3");
    }

    @Test
    void rateLimitFailsAsExternalServiceError() {
        server.expect(requestTo(MALWARE_PIP)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> client(null).recent(GitHubAdvisoryClient.Type.MALWARE, "pip"))
                .isInstanceOf(ExternalServiceException.class)
                .hasMessageStartingWith("GitHub Advisory Database:");
    }

    @Test
    void rejectsEcosystemThatWouldChangeTheQuery() {
        assertThatThrownBy(() -> client(null).recent(GitHubAdvisoryClient.Type.MALWARE, "pip&type=x"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private GitHubAdvisoryClient client(String token) {
        IntegrationProperties base = TestIntegrations.properties();
        IntegrationProperties properties = new IntegrationProperties(base.mavenCentralUrl(), base.npmRegistryUrl(),
                base.npmDownloadsUrl(),
                base.pypiUrl(), base.osvUrl(), base.endOfLifeUrl(), base.githubApiUrl(), token);
        return new GitHubAdvisoryClient(builder, properties, TestIntegrations.caller());
    }
}
