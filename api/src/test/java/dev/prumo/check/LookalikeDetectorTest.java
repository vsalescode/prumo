package dev.prumo.check;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class LookalikeDetectorTest {

    private static final PopularPackages REAL = new PopularPackages();
    private static final LookalikeDetector DETECTOR = new LookalikeDetector(REAL);

    /** Typosquats de verdade, tirados dos alertas de malware do npm no GitHub em dezembro de 2026. */
    private static final List<String> REAL_NPM_TYPOSQUATS = List.of("chroe-devtools-mcp", "chrrome-devtools-mcp",
            "chrome-devtools-mp", "chrome-dvtools-mcp", "hrome-devtools-mcp", "chrome-devtoosl-mcp", "mpc-remote");

    @Test
    void catchesRealTyposquats() {
        assertThat(REAL_NPM_TYPOSQUATS).allSatisfy(name -> assertThat(DETECTOR.find(CheckEcosystem.NPM, name))
                .as(name).hasValueSatisfying(l -> assertThat(l.popular()).isIn("chrome-devtools-mcp", "mcp-remote")));
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "lodahs")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("lodash"));
        assertThat(DETECTOR.find(CheckEcosystem.PYPI, "reqeusts")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("requests"));
    }

    @Test
    void separatorAndScopeSwapsAreTyposToo() {
        // Não há regra própria para isso: trocar o separador ou uma letra do escopo já é distância de edição.
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "express_validator")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("express-validator"));
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "expressvalidator")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("express-validator"));
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "@tipos/node")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("@types/node"));
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "@typess/node")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("@types/node"));
    }

    @Test
    void popularPackagesAreNeverFlagged() {
        // preact fica a uma letra de react, e mysql a um número de mysql2: os dois são populares.
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "preact")).isEmpty();
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "mysql")).isEmpty();
        assertThat(DETECTOR.find(CheckEcosystem.PYPI, "Typing_Extensions")).isEmpty();
    }

    @Test
    void falseAlarmRateAgainstASmallerListStaysUnderTheLimit() {
        // O detector monta com a parte de cima de cada lista e julga a parte de baixo, que são pacotes legítimos e
        // muito usados. Cada acusação ali é alarme falso. A amostra pega um nome a cada cinco, para o teste ser rápido.
        // Em produção o detector compara com a lista inteira, que tem mais vizinhos: a taxa real tende a ser um pouco
        // maior que a medida aqui. Por isso a acusação é um aviso, não um veredito.
        assertThat(falseAlarmRate(CheckEcosystem.NPM, 10_000)).isLessThan(0.02);
        assertThat(falseAlarmRate(CheckEcosystem.PYPI, 7_500)).isLessThan(0.04);
    }

    @Test
    void shortNamesAreNotCompared() {
        PopularPackages popular = small(List.of("react", "vue"));
        LookalikeDetector detector = new LookalikeDetector(popular);

        assertThat(detector.find(CheckEcosystem.NPM, "vua")).isEmpty();
        assertThat(detector.find(CheckEcosystem.NPM, "reakt")).isPresent();
    }

    @Test
    void numbersOnlyAreAnotherVersionOfTheName() {
        LookalikeDetector detector = new LookalikeDetector(small(List.of("blosc2", "@tsconfig/node10")));

        assertThat(detector.find(CheckEcosystem.NPM, "blosc")).isEmpty();
        assertThat(detector.find(CheckEcosystem.NPM, "@tsconfig/node20")).isEmpty();
        assertThat(detector.find(CheckEcosystem.NPM, "blosk2")).isPresent();
    }

    @Test
    void addingANumberIsADisguise() {
        // Malware real do PyPI em 2019.
        assertThat(DETECTOR.find(CheckEcosystem.PYPI, "python3-dateutil")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("python-dateutil"));
        assertThat(DETECTOR.find(CheckEcosystem.NPM, "lodash2")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("lodash"));
    }

    @Test
    void sameScopeComparesOnlyTheName() {
        LookalikeDetector detector = new LookalikeDetector(small(List.of("@types/ms", "@types/react")));

        assertThat(detector.find(CheckEcosystem.NPM, "@types/ip")).isEmpty();
        assertThat(detector.find(CheckEcosystem.NPM, "@types/reakt")).hasValueSatisfying(l -> assertThat(l.popular()).isEqualTo("@types/react"));
    }

    @Test
    void twoEditsOnlyForLongNamesAgainstTheTop() {
        LookalikeDetector detector = new LookalikeDetector(small(List.of("express-validator", "webpack")));

        assertThat(detector.find(CheckEcosystem.NPM, "exprss-validatr")).isPresent();
        // webpack tem 7 letras: duas de diferença não contam.
        assertThat(detector.find(CheckEcosystem.NPM, "wbpak")).isEmpty();
    }

    @Test
    void twoEditsDoNotCountBelowTheTop() {
        // express-validator na posição 1.001, logo abaixo do corte das duas letras.
        List<String> list = new ArrayList<>();
        for (int i = 0; i < LookalikeDetector.TWO_EDITS_TOP; i++) {
            list.add("enchimento-" + i);
        }
        list.add("express-validator");
        LookalikeDetector detector = new LookalikeDetector(small(list));

        assertThat(detector.find(CheckEcosystem.NPM, "exprss-validatr")).isEmpty();
        assertThat(detector.find(CheckEcosystem.NPM, "exprss-validator"))
                .hasValueSatisfying(l -> assertThat(l.rank()).isEqualTo(LookalikeDetector.TWO_EDITS_TOP + 1));
    }

    @Test
    void theMostPopularLookalikeWins() {
        LookalikeDetector detector = new LookalikeDetector(small(List.of("chalk", "chalk2x", "chal")));

        assertThat(detector.find(CheckEcosystem.NPM, "chakl")).hasValueSatisfying(l -> assertThat(l.rank()).isOne());
    }

    @Test
    void distanceCountsAdjacentSwapsAsOne() {
        assertThat(LookalikeDetector.distance("lodash", "lodahs", 1)).isOne();
        assertThat(LookalikeDetector.distance("requests", "reqeusts", 1)).isOne();
        assertThat(LookalikeDetector.distance("abc", "abc", 1)).isZero();
        assertThat(LookalikeDetector.distance("kitten", "sitting", 2)).isEqualTo(3);
        assertThat(LookalikeDetector.distance("a", "abcdef", 2)).isEqualTo(3);
        assertThat(LookalikeDetector.distance("", "ab", 2)).isEqualTo(2);
    }

    private static double falseAlarmRate(CheckEcosystem ecosystem, int cut) {
        List<String> all = REAL.names(ecosystem);
        CheckEcosystem other = ecosystem == CheckEcosystem.NPM ? CheckEcosystem.PYPI : CheckEcosystem.NPM;
        LookalikeDetector detector = new LookalikeDetector(
                new PopularPackages(Map.of(ecosystem, all.subList(0, cut), other, List.of("x")), 1));
        int judged = 0;
        int flagged = 0;
        for (int i = cut; i < all.size(); i += 5) {
            judged++;
            if (detector.find(ecosystem, all.get(i)).isPresent()) {
                flagged++;
            }
        }
        return (double) flagged / judged;
    }

    private static PopularPackages small(List<String> npm) {
        return new PopularPackages(Map.of(CheckEcosystem.NPM, npm, CheckEcosystem.PYPI, List.of("x")), 1);
    }
}
