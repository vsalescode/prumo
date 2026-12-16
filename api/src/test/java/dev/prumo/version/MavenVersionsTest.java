package dev.prumo.version;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MavenVersionsTest {

    @ParameterizedTest
    @ValueSource(strings = {"1.0.0-alpha-1", "2.0.0-beta", "3.0.0-RC1", "6.0.0-M2", "1.0-SNAPSHOT", "21-ea",
            "2.0b1", "5.0.0.CR1", "1.0.0-preview.3", "4.0.0-milestone"})
    void detectsUnstableVersions(String version) {
        assertThat(MavenVersions.isStable(version)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.17.1", "33.0.0-jre", "33.0.0-android", "5.6.15.Final", "4.3.0.RELEASE",
            "1.0-groovy-4.0", "2024.0.1"})
    void acceptsStableVersions(String version) {
        assertThat(MavenVersions.isStable(version)).isTrue();
    }

    @Test
    void latestStableIgnoresPreReleases() {
        assertThat(MavenVersions.latestStable("2.17.1", List.of("2.17.1", "2.18.0", "2.19.0-rc1", "3.0.0-M1")))
                .contains("2.18.0");
    }

    @Test
    void latestStableKeepsTheSameFlavor() {
        List<String> published = List.of("33.0.0-jre", "33.0.0-android", "33.4.0-jre", "33.4.0-android");

        assertThat(MavenVersions.latestStable("33.0.0-jre", published)).contains("33.4.0-jre");
        assertThat(MavenVersions.latestStable("33.0.0-android", published)).contains("33.4.0-android");
    }

    @Test
    void withFlavorSwapsOnlyTheSuffix() {
        assertThat(MavenVersions.withFlavor("33.7.2-android", "jre")).isEqualTo("33.7.2-jre");
        assertThat(MavenVersions.withFlavor("2.15.0", "jre")).isEqualTo("2.15.0");
        assertThat(MavenVersions.withFlavor("33.7.2-android", null)).isEqualTo("33.7.2-android");
    }

    @Test
    void comparesWithMavenOrdering() {
        assertThat(MavenVersions.compare("1.10", "1.9")).isPositive();
        assertThat(MavenVersions.compare("1.0", "1.0.0")).isZero();
        assertThat(MavenVersions.compare("1.0-rc1", "1.0")).isNegative();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "3.2.5      | 3.2.5      | NONE",
            "3.2.5      | 3.2.12     | PATCH",
            "3.2.5      | 3.5.0      | MINOR",
            "3.2.5      | 4.0.1      | MAJOR",
            "33.0.0-jre | 33.4.0-jre | MINOR"})
    void updateType(String current, String latest, UpdateType expected) {
        assertThat(MavenVersions.updateType(current, latest)).isEqualTo(expected);
    }

    @Test
    void rangesAreNotConcrete() {
        assertThat(MavenVersions.concrete("[1.0,2.0)")).isEmpty();
        assertThat(MavenVersions.concrete("1.5")).contains("1.5");
    }
}
