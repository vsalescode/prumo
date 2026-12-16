package dev.prumo.manifest;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/** Escolhe o parser certo para cada ecossistema. */
@Service
public class ManifestService {

    private final Map<Ecosystem, ManifestParser> parsers = new EnumMap<>(Ecosystem.class);

    public ManifestService(List<ManifestParser> parsers) {
        for (ManifestParser parser : parsers) {
            this.parsers.put(parser.ecosystem(), parser);
        }
    }

    public List<Dependency> parse(Ecosystem ecosystem, String content) {
        ManifestParser parser = parsers.get(ecosystem);
        if (parser == null) {
            throw new InvalidManifestException("Ecossistema não suportado: " + ecosystem);
        }
        return parser.parse(content);
    }
}
