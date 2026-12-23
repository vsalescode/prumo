package dev.prumo.check;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Acusa nome parecido com o de um pacote popular. As regras contra alarme falso:
 * <ul>
 * <li>um pacote que já é popular nunca é acusado ({@code preact} fica a uma letra de {@code react});</li>
 * <li>nome com menos de {@value #MIN_LENGTH} letras não é comparado, porque quase todo nome curto fica a uma letra de
 * algum popular;</li>
 * <li>duas letras de diferença só contam em nome com {@value #TWO_EDITS_MIN_LENGTH} letras ou mais e contra os
 * {@value #TWO_EDITS_TOP} mais populares;</li>
 * <li>tirar ou trocar um número não conta ({@code mysql} e {@code mysql2}), mas acrescentar conta
 * ({@code python3-dateutil});</li>
 * <li>com o mesmo escopo do npm, só o nome depois da barra é comparado.</li>
 * </ul>
 * Entre os parecidos, vale o mais popular, que é o que o autor do typosquat queria imitar.
 */
@Component
public class LookalikeDetector {

    static final int MIN_LENGTH = 5;
    private static final Pattern DIGITS = Pattern.compile("[0-9]");
    static final int TWO_EDITS_MIN_LENGTH = 8;
    static final int TWO_EDITS_TOP = 1_000;

    private final PopularPackages popular;
    /** Nome normalizado para o nome do registro, na ordem do ranking. Normalizado uma vez, na subida. */
    private final Map<CheckEcosystem, List<Map.Entry<String, String>>> byRank = new EnumMap<>(CheckEcosystem.class);

    public LookalikeDetector(PopularPackages popular) {
        this.popular = popular;
        for (CheckEcosystem ecosystem : CheckEcosystem.values()) {
            Map<String, String> distinct = new LinkedHashMap<>();
            for (String name : popular.names(ecosystem)) {
                distinct.putIfAbsent(ecosystem.normalize(name), name);
            }
            byRank.put(ecosystem, List.copyOf(new ArrayList<>(distinct.entrySet())));
        }
    }

    /** O pacote popular mais parecido com {@code name}, ou vazio se o nome é popular ou não lembra nenhum. */
    public Optional<Lookalike> find(CheckEcosystem ecosystem, String name) {
        String normalized = ecosystem.normalize(name);
        if (popular.rank(ecosystem, normalized).isPresent() || normalized.length() < MIN_LENGTH) {
            return Optional.empty();
        }
        String scope = scopeOf(normalized);
        List<Map.Entry<String, String>> ranked = byRank.get(ecosystem);
        for (int i = 0; i < ranked.size(); i++) {
            int rank = i + 1;
            if (isTypo(normalized, scope, ranked.get(i).getKey(), rank)) {
                return Optional.of(new Lookalike(ranked.get(i).getValue(), rank));
            }
        }
        return Optional.empty();
    }

    /** @param scope escopo de {@code name}, calculado uma vez por consulta em vez de uma vez por nome popular */
    private static boolean isTypo(String name, String scope, String popularName, int rank) {
        String a = name;
        String b = popularName;
        // Com o mesmo escopo do npm, vale só o nome depois da barra: @types/ip e @types/ms não se parecem.
        if (scope != null && popularName.startsWith(scope)) {
            a = a.substring(scope.length());
            b = b.substring(scope.length());
            if (a.length() < MIN_LENGTH) {
                return false;
            }
        }
        int allowed = a.length() >= TWO_EDITS_MIN_LENGTH && rank <= TWO_EDITS_TOP ? 2 : 1;
        if (distance(a, b, allowed) > allowed) {
            return false;
        }
        // Tirar ou trocar um número é outra versão do mesmo nome: mysql e mysql2, node20 e node10. Acrescentar um número
        // conta, porque é um disfarce comum: python3-dateutil imitou python-dateutil no PyPI em 2019.
        // Fica depois da distância, que já descartou quase todos os nomes.
        String digitsOfA = DIGITS.matcher(a).replaceAll("");
        String digitsOfB = DIGITS.matcher(b).replaceAll("");
        boolean onlyNumbersDiffer = digitsOfA.equals(digitsOfB);
        boolean addsNumbers = a.length() - digitsOfA.length() > b.length() - digitsOfB.length();
        return !onlyNumbersDiffer || addsNumbers;
    }

    /** {@code @escopo/} de um nome do npm, com a barra, ou {@code null} se o nome não tem escopo. */
    private static String scopeOf(String name) {
        int slash = name.indexOf('/');
        return name.startsWith("@") && slash > 0 ? name.substring(0, slash + 1) : null;
    }

    /**
     * Distância de edição com transposição de vizinhas (optimal string alignment): troca, falta, sobra e duas letras
     * vizinhas fora de ordem custam 1 cada. Para de calcular quando passa de {@code max} e devolve {@code max + 1}.
     */
    static int distance(String a, String b, int max) {
        if (Math.abs(a.length() - b.length()) > max) {
            return max + 1;
        }
        int[] twoBack = new int[b.length() + 1];
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            int rowMin = current[0];
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int value = Math.min(Math.min(previous[j] + 1, current[j - 1] + 1), previous[j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    value = Math.min(value, twoBack[j - 2] + 1);
                }
                current[j] = value;
                rowMin = Math.min(rowMin, value);
            }
            if (rowMin > max) {
                return max + 1;
            }
            int[] recycled = twoBack;
            twoBack = previous;
            previous = current;
            current = recycled;
        }
        return Math.min(previous[b.length()], max + 1);
    }
}
