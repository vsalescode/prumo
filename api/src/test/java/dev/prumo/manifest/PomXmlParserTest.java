package dev.prumo.manifest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.prumo.manifest.Dependency.VersionStatus;

class PomXmlParserTest {

    private final PomXmlParser parser = new PomXmlParser();

    @Test
    void listsParentDirectAndManagedDependenciesButNotPluginDependencies() {
        List<Dependency> deps = parser.parse(fixture("spring-app-pom.xml"));

        assertThat(deps).extracting(Dependency::coordinate).containsExactly(
                "org.springframework.boot:spring-boot-starter-parent",
                "org.springframework.boot:spring-boot-starter-web",
                "com.google.guava:guava",
                "com.fasterxml.jackson.core:jackson-databind",
                "com.example:demo-commons",
                "org.acme:mystery",
                "org.junit.jupiter:junit-jupiter",
                "org.testcontainers:testcontainers-bom",
                "org.slf4j:slf4j-api");
        assertThat(deps).allMatch(d -> d.ecosystem() == Ecosystem.MAVEN);
    }

    @Test
    void parentIsADependencyWithParentScope() {
        Dependency parent = find(parser.parse(fixture("spring-app-pom.xml")), "spring-boot-starter-parent");

        assertThat(parent.scope()).isEqualTo("parent");
        assertThat(parent.version()).isEqualTo("3.3.0");
        assertThat(parent.status()).isEqualTo(VersionStatus.DECLARED);
    }

    @Test
    void marksDependencyWithoutVersionAsInherited() {
        Dependency web = find(parser.parse(fixture("spring-app-pom.xml")), "spring-boot-starter-web");

        assertThat(web.version()).isNull();
        assertThat(web.status()).isEqualTo(VersionStatus.INHERITED);
        assertThat(web.scope()).isEqualTo("compile");
    }

    @Test
    void resolvesPropertiesIncludingNestedOnes() {
        List<Dependency> deps = parser.parse(fixture("spring-app-pom.xml"));

        assertThat(find(deps, "guava").version()).isEqualTo("33.0.0-jre");
        assertThat(find(deps, "jackson-databind").version()).isEqualTo("2.17.1");
        assertThat(find(deps, "jackson-databind").status()).isEqualTo(VersionStatus.DECLARED);
    }

    @Test
    void projectVersionFallsBackToParentVersion() {
        Dependency commons = find(parser.parse(fixture("spring-app-pom.xml")), "demo-commons");

        assertThat(commons.group()).isEqualTo("com.example");
        assertThat(commons.version()).isEqualTo("3.3.0");
    }

    @Test
    void keepsUnknownPropertyAndMarksItUnresolved() {
        Dependency mystery = find(parser.parse(fixture("spring-app-pom.xml")), "mystery");

        assertThat(mystery.version()).isEqualTo("${undefined.version}");
        assertThat(mystery.status()).isEqualTo(VersionStatus.UNRESOLVED);
    }

    @Test
    void readsScopes() {
        List<Dependency> deps = parser.parse(fixture("spring-app-pom.xml"));

        assertThat(find(deps, "junit-jupiter").scope()).isEqualTo("test");
        assertThat(find(deps, "testcontainers-bom").scope()).isEqualTo("import");
        assertThat(find(deps, "slf4j-api").scope()).isEqualTo("managed");
    }

    @Test
    void worksWithoutNamespace() {
        String pom = """
                <project>
                  <dependencies>
                    <dependency><groupId>a</groupId><artifactId>b</artifactId><version>1.0</version></dependency>
                  </dependencies>
                </project>""";

        assertThat(parser.parse(pom)).singleElement()
                .extracting(Dependency::coordinate, Dependency::version)
                .containsExactly("a:b", "1.0");
    }

    @Test
    void pomWithoutDependenciesReturnsEmptyList() {
        assertThat(parser.parse("<project><artifactId>x</artifactId></project>")).isEmpty();
    }

    @Test
    void rejectsDoctypeToPreventXxe() {
        assertThatThrownBy(() -> parser.parse(fixture("xxe-pom.xml")))
                .isInstanceOf(InvalidManifestException.class)
                .hasMessage("O pom.xml não pode ter DOCTYPE.");
    }

    @Test
    void rejectsMalformedXml() {
        assertThatThrownBy(() -> parser.parse("<project><dependencies></project>"))
                .isInstanceOf(InvalidManifestException.class);
    }

    @Test
    void rejectsXmlThatIsNotAPom() {
        assertThatThrownBy(() -> parser.parse("<settings/>"))
                .isInstanceOf(InvalidManifestException.class)
                .hasMessageContaining("<project>");
    }

    @Test
    void rejectsBlankContent() {
        assertThatThrownBy(() -> parser.parse("   "))
                .isInstanceOf(InvalidManifestException.class);
    }

    @Test
    void rejectsDependencyWithoutArtifactId() {
        String pom = "<project><dependencies><dependency><groupId>a</groupId></dependency></dependencies></project>";

        assertThatThrownBy(() -> parser.parse(pom))
                .isInstanceOf(InvalidManifestException.class)
                .hasMessageContaining("artifactId");
    }

    @Test
    void resolutionStopsOnSelfReferencingProperty() {
        String resolved = PomXmlParser.resolve("${a}", Map.of("a", "${a}"));

        assertThat(resolved).isEqualTo("${a}");
    }

    private static Dependency find(List<Dependency> deps, String name) {
        return deps.stream().filter(d -> d.name().equals(name)).findFirst().orElseThrow();
    }

    static String fixture(String name) {
        try (InputStream in = PomXmlParserTest.class.getResourceAsStream("/manifests/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
