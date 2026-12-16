package dev.prumo.manifest;

import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * Lê um {@code pom.xml}: dependências diretas e as do {@code dependencyManagement}.
 *
 * <p>Resolve propriedades definidas no próprio arquivo ({@code <properties>}, {@code project.version},
 * {@code project.groupId} e os equivalentes do {@code <parent>}). Não baixa o parent nem BOMs, então versões
 * que só existem lá ficam marcadas como {@link Dependency.VersionStatus#INHERITED} (docs/adr/0002).
 *
 * <p>O XML vem do usuário, então DOCTYPE e entidades externas são bloqueados (docs/adr/0003).
 */
@Component
public class PomXmlParser implements ManifestParser {

    private static final Pattern PROPERTY = Pattern.compile("\\$\\{([^}]+)}");
    private static final int MAX_RESOLUTION_DEPTH = 10;

    @Override
    public Ecosystem ecosystem() {
        return Ecosystem.MAVEN;
    }

    @Override
    public List<Dependency> parse(String content) {
        if (content == null || content.isBlank()) {
            throw new InvalidManifestException("O pom.xml está vazio.");
        }
        Element project = readDocument(content).getDocumentElement();
        if (!"project".equals(localName(project))) {
            throw new InvalidManifestException("O XML não é um pom.xml: o elemento raiz deve ser <project>.");
        }

        Map<String, String> properties = collectProperties(project);
        List<Dependency> result = new ArrayList<>();

        Element dependencies = child(project, "dependencies");
        if (dependencies != null) {
            for (Element dep : children(dependencies, "dependency")) {
                String scope = textOrDefault(child(dep, "scope"), "compile");
                result.add(toDependency(dep, scope, properties));
            }
        }

        Element management = child(project, "dependencyManagement");
        Element managed = management == null ? null : child(management, "dependencies");
        if (managed != null) {
            for (Element dep : children(managed, "dependency")) {
                String scope = "import".equals(text(child(dep, "scope"))) ? "import" : "managed";
                result.add(toDependency(dep, scope, properties));
            }
        }
        return List.copyOf(result);
    }

    private Dependency toDependency(Element dep, String scope, Map<String, String> properties) {
        String groupId = resolve(text(child(dep, "groupId")), properties);
        String artifactId = resolve(text(child(dep, "artifactId")), properties);
        if (artifactId == null || artifactId.isBlank()) {
            throw new InvalidManifestException("Há uma <dependency> sem <artifactId>.");
        }
        String rawVersion = text(child(dep, "version"));
        if (rawVersion == null || rawVersion.isBlank()) {
            return new Dependency(Ecosystem.MAVEN, groupId, artifactId, null, scope,
                    Dependency.VersionStatus.INHERITED);
        }
        String version = resolve(rawVersion, properties);
        Dependency.VersionStatus status = PROPERTY.matcher(version).find()
                ? Dependency.VersionStatus.UNRESOLVED
                : Dependency.VersionStatus.DECLARED;
        return new Dependency(Ecosystem.MAVEN, groupId, artifactId, version, scope, status);
    }

    private static Map<String, String> collectProperties(Element project) {
        Map<String, String> props = new HashMap<>();
        Element parent = child(project, "parent");
        if (parent != null) {
            putIfPresent(props, "project.parent.groupId", text(child(parent, "groupId")));
            putIfPresent(props, "project.parent.version", text(child(parent, "version")));
        }
        String groupId = text(child(project, "groupId"));
        String version = text(child(project, "version"));
        // groupId e version do projeto são herdados do parent quando não declarados.
        putIfPresent(props, "project.groupId", groupId != null ? groupId : props.get("project.parent.groupId"));
        putIfPresent(props, "project.version", version != null ? version : props.get("project.parent.version"));
        putIfPresent(props, "project.artifactId", text(child(project, "artifactId")));

        Element properties = child(project, "properties");
        if (properties != null) {
            for (Element prop : children(properties, null)) {
                putIfPresent(props, localName(prop), text(prop));
            }
        }
        return props;
    }

    /** Substitui {@code ${...}} conhecidas; deixa as desconhecidas como estão. */
    static String resolve(String value, Map<String, String> properties) {
        if (value == null) {
            return null;
        }
        String current = value;
        for (int depth = 0; depth < MAX_RESOLUTION_DEPTH; depth++) {
            Matcher matcher = PROPERTY.matcher(current);
            StringBuilder out = new StringBuilder();
            boolean changed = false;
            while (matcher.find()) {
                String replacement = properties.get(matcher.group(1));
                if (replacement != null) {
                    changed = true;
                    matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
                } else {
                    matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group()));
                }
            }
            matcher.appendTail(out);
            current = out.toString();
            if (!changed) {
                break;
            }
        }
        return current;
    }

    private static Document readDocument(String content) {
        try {
            DocumentBuilder builder = secureFactory().newDocumentBuilder();
            builder.setErrorHandler(null);
            return builder.parse(new InputSource(new StringReader(content)));
        } catch (SAXException e) {
            throw new InvalidManifestException("O pom.xml não é um XML válido: " + e.getMessage(), e);
        } catch (IOException | ParserConfigurationException e) {
            throw new InvalidManifestException("Não foi possível ler o pom.xml.", e);
        }
    }

    private static DocumentBuilderFactory secureFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory;
    }

    // Utilitários de DOM. Ignoram o namespace, que é opcional no pom.xml.

    private static String localName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
    }

    private static Element child(Element parent, String name) {
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && name.equals(localName(e))) {
                return e;
            }
        }
        return null;
    }

    /** Filhos diretos com o nome dado, ou todos os elementos filhos se {@code name} for null. */
    private static List<Element> children(Element parent, String name) {
        List<Element> list = new ArrayList<>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element e && (name == null || name.equals(localName(e)))) {
                list.add(e);
            }
        }
        return list;
    }

    private static String text(Element element) {
        if (element == null) {
            return null;
        }
        String value = element.getTextContent();
        return value == null ? null : value.strip();
    }

    private static String textOrDefault(Element element, String fallback) {
        String value = text(element);
        return value == null || value.isEmpty() ? fallback : value;
    }

    private static void putIfPresent(Map<String, String> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value);
        }
    }
}
