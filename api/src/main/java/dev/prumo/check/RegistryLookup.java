package dev.prumo.check;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import dev.prumo.integration.NpmDownloadsClient;
import dev.prumo.integration.NpmManifest;
import dev.prumo.integration.NpmRegistryClient;
import dev.prumo.integration.PackageHistory;
import dev.prumo.integration.PypiClient;
import dev.prumo.integration.PypiProject;

/**
 * Monta os {@link RegistryFacts} de um pacote a partir das respostas do npm e do PyPI.
 *
 * <p>Qualquer falha de um serviço sobe como exceção: um dado que não chegou nunca vira "não existe" nem "poucos
 * downloads".
 */
@Component
public class RegistryLookup {

    private final NpmRegistryClient npm;
    private final NpmDownloadsClient npmDownloads;
    private final PypiClient pypi;

    public RegistryLookup(NpmRegistryClient npm, NpmDownloadsClient npmDownloads, PypiClient pypi) {
        this.npm = npm;
        this.npmDownloads = npmDownloads;
        this.pypi = pypi;
    }

    /** @return vazio se o registro não conhece o pacote, nem como despublicado */
    public Optional<RegistryFacts> facts(CheckEcosystem ecosystem, String name) {
        return switch (ecosystem) {
            case NPM -> npmFacts(name);
            case PYPI -> pypi.project(name).map(RegistryLookup::pypiFacts);
        };
    }

    private Optional<RegistryFacts> npmFacts(String name) {
        Optional<PackageHistory> history = npm.checkHistory(name);
        if (history.isEmpty()) {
            return Optional.empty();
        }
        Optional<NpmManifest> manifest = npm.latestManifest(name);
        if (manifest.isEmpty()) {
            // O documento existe, mas sem versão para instalar: o npm guarda o histórico do que foi despublicado.
            return Optional.of(new RegistryFacts(null, history.get().firstPublished(), history.get().versions(),
                    true, null, List.of(), null, null));
        }
        NpmManifest latest = manifest.get();
        Long downloads = npmDownloads.lastWeek(name).orElse(null);
        return Optional.of(new RegistryFacts(latest.version(), history.get().firstPublished(),
                history.get().versions(), false, latest.deprecation(), latest.installScripts(), latest.repository(),
                downloads));
    }

    private static RegistryFacts pypiFacts(PypiProject project) {
        return new RegistryFacts(project.latestVersion(), project.history().firstPublished(),
                project.history().versions(), false, project.deprecation(), List.of(), project.repository(), null);
    }
}
