package dev.prumo.manifest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Lê um {@code package.json}: {@code dependencies} (runtime) e {@code devDependencies} (dev). */
@Component
public class PackageJsonParser implements ManifestParser {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Override
    public Ecosystem ecosystem() {
        return Ecosystem.NPM;
    }

    @Override
    public List<Dependency> parse(String content) {
        if (content == null || content.isBlank()) {
            throw new InvalidManifestException("O package.json está vazio.");
        }
        JsonNode root;
        try {
            root = mapper.readTree(content);
        } catch (JacksonException e) {
            throw new InvalidManifestException("O package.json não é um JSON válido: " + e.getOriginalMessage(), e);
        }
        if (root == null || !root.isObject()) {
            throw new InvalidManifestException("O package.json deve ser um objeto JSON.");
        }

        List<Dependency> result = new ArrayList<>();
        addSection(root, "dependencies", "runtime", result);
        addSection(root, "devDependencies", "dev", result);
        return List.copyOf(result);
    }

    private static void addSection(JsonNode root, String field, String scope, List<Dependency> out) {
        JsonNode section = root.get(field);
        if (section == null || section.isNull()) {
            return;
        }
        if (!section.isObject()) {
            throw new InvalidManifestException("O campo \"" + field + "\" deve ser um objeto.");
        }
        for (Map.Entry<String, JsonNode> entry : section.properties()) {
            String fullName = entry.getKey();
            String version = entry.getValue().isString() ? entry.getValue().asString().strip() : null;
            String group = null;
            String name = fullName;
            // Pacotes com escopo: "@types/node" -> group "@types", name "node".
            int slash = fullName.indexOf('/');
            if (fullName.startsWith("@") && slash > 0) {
                group = fullName.substring(0, slash);
                name = fullName.substring(slash + 1);
            }
            Dependency.VersionStatus status = version == null || version.isEmpty()
                    ? Dependency.VersionStatus.UNRESOLVED
                    : Dependency.VersionStatus.DECLARED;
            out.add(new Dependency(Ecosystem.NPM, group, name, version, scope, status));
        }
    }
}
