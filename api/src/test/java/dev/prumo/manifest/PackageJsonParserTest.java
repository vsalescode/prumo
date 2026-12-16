package dev.prumo.manifest;

import static dev.prumo.manifest.PomXmlParserTest.fixture;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.prumo.manifest.Dependency.VersionStatus;

class PackageJsonParserTest {

    private final PackageJsonParser parser = new PackageJsonParser();

    @Test
    void readsRuntimeAndDevDependencies() {
        List<Dependency> deps = parser.parse(fixture("package.json"));

        assertThat(deps)
                .extracting(Dependency::coordinate, Dependency::version, Dependency::scope, Dependency::status)
                .containsExactly(
                        tuple("react", "^19.0.0", "runtime", VersionStatus.DECLARED),
                        tuple("@tanstack/react-query", "5.59.0", "runtime", VersionStatus.DECLARED),
                        tuple("vite", "~6.0.1", "dev", VersionStatus.DECLARED),
                        tuple("@types/node", "", "dev", VersionStatus.UNRESOLVED));
    }

    @Test
    void splitsScopedPackageName() {
        Dependency query = parser.parse(fixture("package.json")).get(1);

        assertThat(query.group()).isEqualTo("@tanstack");
        assertThat(query.name()).isEqualTo("react-query");
    }

    @Test
    void packageWithoutDependenciesReturnsEmptyList() {
        assertThat(parser.parse("{\"name\":\"x\"}")).isEmpty();
    }

    @Test
    void rejectsInvalidJson() {
        assertThatThrownBy(() -> parser.parse("{\"dependencies\": {"))
                .isInstanceOf(InvalidManifestException.class)
                .hasMessageContaining("JSON válido");
    }

    @Test
    void rejectsJsonThatIsNotAnObject() {
        assertThatThrownBy(() -> parser.parse("[1, 2]"))
                .isInstanceOf(InvalidManifestException.class);
    }

    @Test
    void rejectsDependenciesThatAreNotAnObject() {
        assertThatThrownBy(() -> parser.parse("{\"dependencies\": [\"react\"]}"))
                .isInstanceOf(InvalidManifestException.class)
                .hasMessageContaining("dependencies");
    }
}
