package dev.prumo.check;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

import org.springframework.stereotype.Component;

/**
 * Os pacotes mais populares de cada ecossistema, lidos uma vez das listas em {@code popular/} (geradas por
 * {@code api/scripts/atualizar-populares.mjs}). A posição na lista é o ranking: 1 é o mais popular.
 */
@Component
public class PopularPackages {

    /** Uma lista com menos nomes que isso veio cortada ou errada, e a API não deve subir com ela. */
    static final int MIN_NAMES = 10_000;

    private final Map<CheckEcosystem, List<String>> names = new EnumMap<>(CheckEcosystem.class);
    private final Map<CheckEcosystem, Map<String, Integer>> ranks = new EnumMap<>(CheckEcosystem.class);

    public PopularPackages() {
        this(Map.of(CheckEcosystem.NPM, read("popular/npm.txt"), CheckEcosystem.PYPI, read("popular/pypi.txt")), MIN_NAMES);
    }

    PopularPackages(Map<CheckEcosystem, List<String>> lists, int minNames) {
        for (CheckEcosystem ecosystem : CheckEcosystem.values()) {
            List<String> list = lists.getOrDefault(ecosystem, List.of());
            if (list.size() < minNames) {
                throw new IllegalStateException("lista de populares do " + ecosystem + " com só " + list.size() + " nomes");
            }
            Map<String, Integer> rank = new HashMap<>();
            for (String name : list) {
                // Dois nomes que a normalização junta ficam com a posição do mais popular.
                rank.putIfAbsent(ecosystem.normalize(name), rank.size() + 1);
            }
            names.put(ecosystem, List.copyOf(list));
            ranks.put(ecosystem, Map.copyOf(rank));
        }
    }

    /** Posição do pacote no ranking, ou vazio se ele não está entre os populares. */
    public OptionalInt rank(CheckEcosystem ecosystem, String name) {
        Integer rank = ranks.get(ecosystem).get(ecosystem.normalize(name));
        return rank == null ? OptionalInt.empty() : OptionalInt.of(rank);
    }

    /** Os nomes como o registro os escreve, do mais popular para o menos. */
    public List<String> names(CheckEcosystem ecosystem) {
        return names.get(ecosystem);
    }

    /** Um nome por linha; linha vazia e linha com {@code #} (o cabeçalho com fonte, data e licença) ficam de fora. */
    static List<String> read(String resource) {
        InputStream in = PopularPackages.class.getClassLoader().getResourceAsStream(resource);
        if (in == null) {
            throw new IllegalStateException("lista de populares não encontrada: " + resource);
        }
        List<String> list = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                String name = line.strip();
                if (!name.isEmpty() && !name.startsWith("#")) {
                    list.add(name);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return list;
    }
}
