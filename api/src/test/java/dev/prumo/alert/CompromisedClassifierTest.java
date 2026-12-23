package dev.prumo.alert;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import dev.prumo.alert.CompromisedReport.CompromisedPackage;
import dev.prumo.alert.CompromisedReport.Kind;
import dev.prumo.integration.Advisory;
import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.PackageHistory;
import dev.prumo.integration.Severity;

class CompromisedClassifierTest {

    private static final Instant PUBLISHED = Instant.parse("2026-12-22T12:30:47Z");

    private final Map<String, AtomicInteger> calls = new ConcurrentHashMap<>();

    @Test
    void wholePackageRangeIsMaliciousWithoutAskingTheRegistry() {
        List<CompromisedPackage> packages = classify(AlertEcosystem.NPM, Map.of(),
                advisory("GHSA-a", "npm", "evil-pkg", ">= 0"),
                advisory("GHSA-b", "maven", "io.x:y", "> 0"));

        assertThat(packages).extracting(CompromisedPackage::kind).containsExactly(Kind.MALICIOUS);
        assertThat(calls).isEmpty();
    }

    @Test
    void oldPackageWithManyVersionsWasHijacked() {
        List<CompromisedPackage> packages = classify(AlertEcosystem.PYPI,
                Map.of("pymilvus", Optional.of(new PackageHistory(Instant.parse("2019-06-16T07:50:40Z"), 154))),
                advisory("GHSA-3qrm-jmpj-x547", "pip", "pymilvus", "= 3.0.6"));

        CompromisedPackage pymilvus = packages.getFirst();
        assertThat(pymilvus.kind()).isEqualTo(Kind.HIJACKED);
        assertThat(pymilvus.packageSince()).isEqualTo(Instant.parse("2019-06-16T07:50:40Z"));
        assertThat(pymilvus.versionCount()).isEqualTo(154);
        assertThat(pymilvus.affectedRanges()).containsExactly("= 3.0.6");
    }

    @Test
    void youngOrSmallPackageIsMalicious() {
        List<CompromisedPackage> packages = classify(AlertEcosystem.NPM, Map.of(
                        "termtint", Optional.of(new PackageHistory(Instant.parse("2026-12-18T05:23:01Z"), 4)),
                        "few", Optional.of(new PackageHistory(Instant.parse("2020-01-01T00:00:00Z"), 3))),
                advisory("GHSA-t", "npm", "termtint", "= 1.0.0"),
                advisory("GHSA-f", "npm", "few", "= 1.0.0"));

        assertThat(packages).extracting(CompromisedPackage::kind).containsExactly(Kind.MALICIOUS, Kind.MALICIOUS);
    }

    @Test
    void packageGoneFromTheRegistryIsMalicious() {
        List<CompromisedPackage> packages = classify(AlertEcosystem.PYPI, Map.of("wsebetvsex", Optional.empty()),
                advisory("GHSA-w", "pip", "wsebetvsex", "= 1.2.0"));

        assertThat(packages.getFirst().kind()).isEqualTo(Kind.MALICIOUS);
        assertThat(packages.getFirst().versionCount()).isNull();
    }

    @Test
    void mavenDecidesByVersionCountOnly() {
        List<CompromisedPackage> packages = classify(AlertEcosystem.MAVEN,
                Map.of("org.mvnpm:posthog-node", Optional.of(new PackageHistory(null, 40))),
                advisory("GHSA-m", "maven", "org.mvnpm:posthog-node", "= 4.18.1"));

        assertThat(packages.getFirst().kind()).isEqualTo(Kind.HIJACKED);
    }

    @Test
    void registryFailureLeavesThePackageUnverified() {
        CompromisedClassifier classifier = new CompromisedClassifier((eco, name) -> {
            throw new ExternalServiceException(ExternalService.PYPI, "fora do ar", null);
        }, 2);

        CompromisedClassifier.Result result = classifier.classify(AlertEcosystem.PYPI,
                List.of(advisory("GHSA-x", "pip", "x", "= 1.0")));

        assertThat(result.packages().getFirst().kind()).isEqualTo(Kind.UNVERIFIED);
        assertThat(result.unverified()).isOne();
    }

    @Test
    void unreadableRegistryAnswerIsUnverifiedNotMalicious() {
        CompromisedClassifier classifier = new CompromisedClassifier((eco, name) -> {
            throw new ExternalServiceException(ExternalService.NPM_HISTORY, "documento do registro sem o objeto time", null);
        }, 2);

        CompromisedClassifier.Result result = classifier.classify(AlertEcosystem.NPM,
                List.of(advisory("GHSA-c", "npm", "chalk", "= 5.6.1")));

        assertThat(result.packages().getFirst().kind()).isEqualTo(Kind.UNVERIFIED);
    }

    @Test
    void joinsTheRangesOfOnePackageAndLooksItUpOnce() {
        Advisory termtint = new Advisory("GHSA-rjhg", null, "u", "Malware in termtint", null, Severity.CRITICAL, null,
                PUBLISHED, List.of(
                        new Advisory.AffectedPackage("npm", "termtint", "= 1.0.0", null),
                        new Advisory.AffectedPackage("npm", "termtint", "= 1.0.2", null),
                        new Advisory.AffectedPackage("npm", "termtint", "= 1.0.1", null)));

        List<CompromisedPackage> packages = classify(AlertEcosystem.NPM,
                Map.of("termtint", Optional.of(new PackageHistory(Instant.parse("2026-12-18T05:23:01Z"), 4))), termtint);

        assertThat(packages).hasSize(1);
        assertThat(packages.getFirst().affectedRanges()).containsExactly("= 1.0.0", "= 1.0.2", "= 1.0.1");
        assertThat(calls.get("termtint")).hasValue(1);
    }

    @Test
    void reasonDropsSourceHeaderCreditsAndGenericText() {
        assertThat(CompromisedClassifier.details("## Source: amazon-inspector (37757d43)\nAn injected block runs on import."))
                .isEqualTo("An injected block runs on import.");
        assertThat(CompromisedClassifier.details("## Source: kam193 (e193)\nExfiltrates host info.\n\n\n---\n\nCategory: PENTEST"))
                .isEqualTo("Exfiltrates host info.");
        assertThat(CompromisedClassifier.details("---\n\nCredit: [OpenSSF](https://github.com/ossf)")).isNull();
        assertThat(CompromisedClassifier.details("---\n_-= Per source details. Do not edit below this line.=-_\n\n"
                + "## Source: google-open-source-security (ea90a592)\nThis package was compromised by the worm."))
                .isEqualTo("This package was compromised by the worm.");
        assertThat(CompromisedClassifier.details("Any computer that has this package installed or running should be "
                + "considered fully compromised. All secrets...")).isNull();
        assertThat(CompromisedClassifier.details(null)).isNull();
    }

    @Test
    void recognisesRangesThatCoverEveryVersion() {
        assertThat(CompromisedClassifier.coversWholePackage(">= 0")).isTrue();
        assertThat(CompromisedClassifier.coversWholePackage("> 0")).isTrue();
        assertThat(CompromisedClassifier.coversWholePackage(">= 0.0.0")).isTrue();
        assertThat(CompromisedClassifier.coversWholePackage(null)).isTrue();
        assertThat(CompromisedClassifier.coversWholePackage("= 0.1.6")).isFalse();
        assertThat(CompromisedClassifier.coversWholePackage(">= 0.5, < 1.0")).isFalse();
    }

    private List<CompromisedPackage> classify(AlertEcosystem ecosystem, Map<String, Optional<PackageHistory>> registry,
                                              Advisory... advisories) {
        CompromisedClassifier classifier = new CompromisedClassifier((eco, name) -> {
            calls.computeIfAbsent(name, n -> new AtomicInteger()).incrementAndGet();
            return registry.get(name);
        }, 2);
        return classifier.classify(ecosystem, List.of(advisories)).packages();
    }

    private static Advisory advisory(String id, String ecosystem, String name, String range) {
        return new Advisory(id, null, "https://github.com/advisories/" + id, "Malware in " + name, null,
                Severity.CRITICAL, null, PUBLISHED, List.of(new Advisory.AffectedPackage(ecosystem, name, range, null)));
    }
}
