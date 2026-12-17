package dev.prumo.version;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class SemVerTest {

    @Test
    void parsesFullAndPartialVersions() {
        assertThat(SemVer.parse("1.2.3")).contains(new SemVer(1, 2, 3, null));
        assertThat(SemVer.parse("v2")).contains(new SemVer(2, 0, 0, null));
        assertThat(SemVer.parse("1.2.3-rc.1+build.5")).contains(new SemVer(1, 2, 3, "rc.1"));
        assertThat(SemVer.parse("latest")).isEmpty();
        assertThat(SemVer.parse(null)).isEmpty();
    }

    @Test
    void ordersAsTheSpecificationExample() {
        // Exemplo de precedência da seção 11 do semver.org.
        List<String> ordered = List.of("1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta",
                "1.0.0-beta.2", "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0", "1.0.1", "1.1.0", "2.0.0");

        List<String> sorted = ordered.reversed().stream()
                .map(v -> SemVer.parse(v).orElseThrow())
                .sorted()
                .map(SemVer::toString)
                .toList();

        assertThat(sorted).isEqualTo(ordered);
    }

    @Test
    void ignoresBuildMetadataWhenComparing() {
        assertThat(Stream.of("1.0.0+a", "1.0.0+b").map(v -> SemVer.parse(v).orElseThrow()).distinct()).hasSize(1);
    }
}
