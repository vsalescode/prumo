package dev.prumo.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class PopularPackagesTest {

    /** As listas de verdade, empacotadas na API. */
    private static final PopularPackages REAL = new PopularPackages();

    @Test
    void realListsLoadWithoutTheHeader() {
        assertThat(REAL.names(CheckEcosystem.NPM)).hasSizeGreaterThan(20_000).doesNotContainNull()
                .noneMatch(name -> name.startsWith("#") || name.isBlank());
        assertThat(REAL.names(CheckEcosystem.PYPI)).hasSize(15_000);
        assertThat(REAL.rank(CheckEcosystem.NPM, "react")).isPresent();
        assertThat(REAL.rank(CheckEcosystem.NPM, "@types/node")).isPresent();
        assertThat(REAL.rank(CheckEcosystem.PYPI, "requests")).isPresent();
    }

    @Test
    void pypiNamesMatchTheWayPipDoes() {
        assertThat(REAL.rank(CheckEcosystem.PYPI, "Typing_Extensions"))
                .isEqualTo(REAL.rank(CheckEcosystem.PYPI, "typing-extensions"));
        assertThat(REAL.rank(CheckEcosystem.PYPI, "typing.extensions")).isPresent();
        // No npm o separador conta: são pacotes diferentes.
        assertThat(CheckEcosystem.NPM.normalize("Lodash_Es")).isEqualTo("lodash_es");
    }

    @Test
    void rankIsThePositionInTheList() {
        PopularPackages popular = small(List.of("a", "b", "c"), List.of("X_Y", "x-y", "z"));

        assertThat(popular.rank(CheckEcosystem.NPM, "a")).hasValue(1);
        assertThat(popular.rank(CheckEcosystem.NPM, "C")).hasValue(3);
        assertThat(popular.rank(CheckEcosystem.NPM, "d")).isEmpty();
        // Dois nomes que viram o mesmo ficam com a posição do primeiro.
        assertThat(popular.rank(CheckEcosystem.PYPI, "x.y")).hasValue(1);
        assertThat(popular.rank(CheckEcosystem.PYPI, "z")).hasValue(2);
    }

    @Test
    void aShortListIsRefused() {
        assertThatThrownBy(() -> new PopularPackages(Map.of(CheckEcosystem.NPM, List.of("a"), CheckEcosystem.PYPI, List.of("b")), 2))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("NPM");
        assertThatThrownBy(() -> PopularPackages.read("popular/nao-existe.txt")).isInstanceOf(IllegalStateException.class);
    }

    private static PopularPackages small(List<String> npm, List<String> pypi) {
        return new PopularPackages(Map.of(CheckEcosystem.NPM, npm, CheckEcosystem.PYPI, pypi), 1);
    }
}
