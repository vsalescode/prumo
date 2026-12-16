package dev.prumo.manifest;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

/** Confere o tamanho do manifesto e escolhe o parser certo para cada ecossistema. */
@Service
public class ManifestService {

    private final Map<Ecosystem, ManifestParser> parsers = new EnumMap<>(Ecosystem.class);
    private final ManifestProperties properties;

    public ManifestService(List<ManifestParser> parsers, ManifestProperties properties) {
        this.properties = properties;
        for (ManifestParser parser : parsers) {
            this.parsers.put(parser.ecosystem(), parser);
        }
    }

    public List<Dependency> parse(Ecosystem ecosystem, String content) {
        if (content != null && content.length() > properties.maxLength()) {
            throw new InvalidManifestException(
                    "O manifesto passa do limite de " + properties.maxLength() + " caracteres.");
        }
        ManifestParser parser = parsers.get(ecosystem);
        if (parser == null) {
            throw new InvalidManifestException("Ecossistema não suportado: " + ecosystem);
        }
        return parser.parse(content);
    }
}
