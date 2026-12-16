package dev.prumo.version;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class NpmVersionsTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "^1.2.3       ; 1.2.3",
            "~1.2         ; 1.2.0",
            "1.x          ; 1.0.0",
            "1.2.*        ; 1.2.0",
            ">=2 <3       ; 2.0.0",
            "1.2.3 - 2.0.0 ; 1.2.3",
            "^16 || ^18   ; 18.0.0",
            "=v3.0.1      ; 3.0.1",
            "4.17.21      ; 4.17.21"})
    void concreteIsTheLowestVersionTheRangeAccepts(String range, String expected) {
        assertThat(NpmVersions.concrete(range)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "latest", "x", "<2.0.0", "git+https://github.com/a/b.git", "file:../lib",
            "workspace:^1.0.0", "github:user/repo", ""})
    void concreteIsEmptyForRangesWithoutARegistryVersion(String range) {
        assertThat(NpmVersions.concrete(range)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "^1.2.3 | 1.9.0  | true",
            "^1.2.3 | 2.0.0  | false",
            "^0.2.3 | 0.2.9  | true",
            "^0.2.3 | 0.3.0  | false",
            "^0.0.3 | 0.0.4  | false",
            "~1.2.3 | 1.2.9  | true",
            "~1.2.3 | 1.3.0  | false",
            ">=1.0  | 5.0.0  | true",
            "1.x    | 1.8.0  | true",
            "1.2.3  | 1.2.3  | true",
            "1.2.3  | 1.2.4  | false",
            "^1.2.3 | 1.0.0  | false"})
    void allowsMatchesNpmRangeSemantics(String range, String version, boolean expected) {
        assertThat(NpmVersions.allows(range, version)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1.2.3 | 1.2.3 | NONE",
            "1.2.3 | 1.2.9 | PATCH",
            "1.2.3 | 1.4.0 | MINOR",
            "1.2.3 | 3.0.0 | MAJOR",
            "2.0.0 | 1.9.0 | NONE",
            "1.0.0-rc.1 | 1.0.0 | PATCH"})
    void updateTypeComparesMajorMinorPatch(String current, String latest, UpdateType expected) {
        assertThat(NpmVersions.updateType(current, latest)).isEqualTo(expected);
    }
}
