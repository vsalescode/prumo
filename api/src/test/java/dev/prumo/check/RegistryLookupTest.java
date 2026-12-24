package dev.prumo.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.NpmDownloadsClient;
import dev.prumo.integration.NpmManifest;
import dev.prumo.integration.NpmRegistryClient;
import dev.prumo.integration.PackageHistory;
import dev.prumo.integration.PypiClient;
import dev.prumo.integration.PypiProject;

class RegistryLookupTest {

    private static final Instant CREATED = Instant.parse("2013-08-03T00:21:56Z");

    private final NpmRegistryClient npm = mock(NpmRegistryClient.class);
    private final NpmDownloadsClient downloads = mock(NpmDownloadsClient.class);
    private final PypiClient pypi = mock(PypiClient.class);
    private final RegistryLookup lookup = new RegistryLookup(npm, downloads, pypi);

    @Test
    void npmJoinsHistoryManifestAndDownloads() {
        when(npm.checkHistory("chalk")).thenReturn(Optional.of(new PackageHistory(CREATED, 40)));
        when(npm.latestManifest("chalk")).thenReturn(Optional.of(
                new NpmManifest("5.4.1", null, List.of("postinstall"), "https://github.com/chalk/chalk")));
        when(downloads.lastWeek("chalk")).thenReturn(Optional.of(300_000_000L));

        assertThat(lookup.facts(CheckEcosystem.NPM, "chalk")).contains(new RegistryFacts("5.4.1", CREATED, 40, false,
                null, List.of("postinstall"), "https://github.com/chalk/chalk", 300_000_000L));
    }

    @Test
    void npmPackageWithoutDocumentDoesNotExist() {
        when(npm.checkHistory("chalkk")).thenReturn(Optional.empty());

        assertThat(lookup.facts(CheckEcosystem.NPM, "chalkk")).isEmpty();
        verify(downloads, never()).lastWeek(anyString());
    }

    @Test
    void npmDocumentWithoutInstallableVersionIsUnpublished() {
        when(npm.checkHistory("gone")).thenReturn(Optional.of(new PackageHistory(CREATED, 3)));
        when(npm.latestManifest("gone")).thenReturn(Optional.empty());

        RegistryFacts facts = lookup.facts(CheckEcosystem.NPM, "gone").orElseThrow();

        assertThat(facts.unpublished()).isTrue();
        assertThat(facts.latestVersion()).isNull();
        assertThat(facts.versions()).isEqualTo(3);
    }

    @Test
    void npmWithoutDownloadCountKeepsItNull() {
        when(npm.checkHistory("novo")).thenReturn(Optional.of(new PackageHistory(CREATED, 1)));
        when(npm.latestManifest("novo")).thenReturn(Optional.of(new NpmManifest("1.0.0", null, List.of(), null)));
        when(downloads.lastWeek("novo")).thenReturn(Optional.empty());

        assertThat(lookup.facts(CheckEcosystem.NPM, "novo").orElseThrow().weeklyDownloads()).isNull();
    }

    @Test
    void npmSecurityHolderIsRecognized() {
        when(npm.checkHistory("termtint")).thenReturn(Optional.of(new PackageHistory(CREATED, 4)));
        when(npm.latestManifest("termtint")).thenReturn(Optional.of(
                new NpmManifest(RegistryFacts.NPM_SECURITY_HOLDER, null, List.of(), null)));
        when(downloads.lastWeek("termtint")).thenReturn(Optional.of(752L));

        assertThat(lookup.facts(CheckEcosystem.NPM, "termtint").orElseThrow().securityHolder()).isTrue();
    }

    @Test
    void downloadFailureKeepsTheOtherFactsAndSaysSo() {
        when(npm.checkHistory("termtint")).thenReturn(Optional.of(new PackageHistory(CREATED, 4)));
        when(npm.latestManifest("termtint")).thenReturn(Optional.of(
                new NpmManifest(RegistryFacts.NPM_SECURITY_HOLDER, null, List.of(), null)));
        when(downloads.lastWeek("termtint"))
                .thenThrow(new ExternalServiceException(ExternalService.NPM_DOWNLOADS, "timeout", null));

        RegistryFacts facts = lookup.facts(CheckEcosystem.NPM, "termtint").orElseThrow();

        assertThat(facts.securityHolder()).isTrue();
        assertThat(facts.weeklyDownloads()).isNull();
        assertThat(facts.downloadsUnavailable()).isTrue();
    }

    @Test
    void registryFailureStillFails() {
        when(npm.checkHistory("chalk"))
                .thenThrow(new ExternalServiceException(ExternalService.NPM_CHECK, "timeout", null));

        assertThatThrownBy(() -> lookup.facts(CheckEcosystem.NPM, "chalk"))
                .isInstanceOf(ExternalServiceException.class);
    }

    @Test
    void pypiComesFromTheProjectWithoutDownloadsOrScripts() {
        when(pypi.project("six")).thenReturn(Optional.of(new PypiProject(
                new PackageHistory(CREATED, 50), "1.17.0", null, "https://github.com/benjaminp/six")));

        assertThat(lookup.facts(CheckEcosystem.PYPI, "six")).contains(new RegistryFacts("1.17.0", CREATED, 50, false,
                null, List.of(), "https://github.com/benjaminp/six", null));
    }

    @Test
    void pypiUnknownProjectDoesNotExist() {
        when(pypi.project("sixx")).thenReturn(Optional.empty());

        assertThat(lookup.facts(CheckEcosystem.PYPI, "sixx")).isEmpty();
    }
}
