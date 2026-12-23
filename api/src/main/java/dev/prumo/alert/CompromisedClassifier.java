package dev.prumo.alert;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.prumo.alert.CompromisedReport.CompromisedPackage;
import dev.prumo.alert.CompromisedReport.Kind;
import dev.prumo.integration.Advisory;
import dev.prumo.integration.PackageHistory;

/**
 * Separa versão sequestrada de pacote criado para atacar (docs/adr/0009).
 *
 * <p>Quando o alerta afeta todas as versões, o pacote nasceu malicioso e não há o que consultar. Quando afeta
 * só algumas, o registro decide: um pacote que já existia {@link #ESTABLISHED_AGE} antes do alerta e tinha mais
 * de {@link #ESTABLISHED_VERSIONS} versões era um pacote de verdade que foi sequestrado. No Maven o registro não
 * informa datas, e vale só a contagem de versões.
 */
class CompromisedClassifier {

    static final Duration ESTABLISHED_AGE = Duration.ofDays(90);
    static final int ESTABLISHED_VERSIONS = 3;

    /** Faixa que cobre todas as versões: {@code >= 0}, {@code > 0} ou vazia. */
    private static final Pattern WHOLE_PACKAGE = Pattern.compile("\\s*(>=?\\s*0(\\.0)*)?\\s*");
    /**
     * Abertura que o GitHub põe antes dos relatórios importados: um {@code ---} e o aviso "Per source details".
     * O motivo vem depois dela, então ela sai antes de cortar no separador.
     */
    private static final Pattern PER_SOURCE_OPENING =
            Pattern.compile("(?m)^---\\s*\\R+_-= Per source details\\..*=-_[ \\t]*\\R?");
    /** Linha que diz de qual análise veio o alerta, com o hash do relatório. */
    private static final Pattern SOURCE_HEADER = Pattern.compile("(?m)^## Source: .*\\R?");
    /** Linha só com {@code ---}: o que vem depois são créditos e categoria, não o motivo. */
    private static final Pattern SEPARATOR = Pattern.compile("(?m)^---\\s*$");
    /** Trecho do texto que o GitHub repete em todo alerta de malware sem análise própria. */
    private static final String GENERIC_MALWARE_TEXT = "should be considered fully compromised";

    @FunctionalInterface
    interface HistoryLookup {
        Optional<PackageHistory> lookup(AlertEcosystem ecosystem, String name);
    }

    record Result(List<CompromisedPackage> packages, int unverified) {
    }

    private final HistoryLookup history;
    private final int maxConcurrentLookups;

    CompromisedClassifier(HistoryLookup history, int maxConcurrentLookups) {
        this.history = history;
        this.maxConcurrentLookups = Math.max(1, maxConcurrentLookups);
    }

    Result classify(AlertEcosystem ecosystem, List<Advisory> advisories) {
        List<Entry> entries = entries(ecosystem, advisories);
        Map<String, Future<Optional<PackageHistory>>> lookups = new LinkedHashMap<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(maxConcurrentLookups)) {
            for (Entry entry : entries) {
                if (!entry.wholePackage()) {
                    lookups.computeIfAbsent(entry.name(), name -> pool.submit(() -> history.lookup(ecosystem, name)));
                }
            }
            List<CompromisedPackage> packages = new ArrayList<>();
            int unverified = 0;
            for (Entry entry : entries) {
                CompromisedPackage pkg = entry.wholePackage()
                        ? entry.toPackage(Kind.MALICIOUS, null)
                        : classify(entry, lookups.get(entry.name()));
                if (pkg.kind() == Kind.UNVERIFIED) {
                    unverified++;
                }
                packages.add(pkg);
            }
            return new Result(List.copyOf(packages), unverified);
        }
    }

    private static CompromisedPackage classify(Entry entry, Future<Optional<PackageHistory>> lookup) {
        Optional<PackageHistory> found;
        try {
            found = lookup.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return entry.toPackage(Kind.UNVERIFIED, null);
        } catch (ExecutionException e) {
            return entry.toPackage(Kind.UNVERIFIED, null);
        }
        if (found.isEmpty()) {
            // Sumiu do registro: o registro apaga o pacote que nasceu malicioso inteiro.
            return entry.toPackage(Kind.MALICIOUS, null);
        }
        PackageHistory history = found.get();
        return entry.toPackage(isEstablished(history, entry.advisory().publishedAt()) ? Kind.HIJACKED : Kind.MALICIOUS,
                history);
    }

    static boolean isEstablished(PackageHistory history, Instant advisoryPublished) {
        if (history.versions() <= ESTABLISHED_VERSIONS) {
            return false;
        }
        if (history.firstPublished() == null) {
            return true;
        }
        Instant reference = advisoryPublished == null ? Instant.now() : advisoryPublished;
        return history.firstPublished().isBefore(reference.minus(ESTABLISHED_AGE));
    }

    /**
     * O motivo do alerta, sem o cabeçalho de origem ({@code ## Source: amazon-inspector (hash)}) e sem o que vem
     * depois do separador {@code ---} (créditos, categoria). {@code null} quando é o texto padrão do GitHub.
     */
    static String details(String description) {
        if (description == null || description.contains(GENERIC_MALWARE_TEXT)) {
            return null;
        }
        String text = PER_SOURCE_OPENING.matcher(description).replaceAll("");
        text = SOURCE_HEADER.matcher(text).replaceAll("");
        Matcher separator = SEPARATOR.matcher(text);
        if (separator.find()) {
            text = text.substring(0, separator.start());
        }
        text = text.strip();
        return text.isEmpty() ? null : text;
    }

    static boolean coversWholePackage(String range) {
        return range == null || WHOLE_PACKAGE.matcher(range).matches();
    }

    /** Um item por alerta e pacote do ecossistema, juntando as faixas: o GitHub repete o pacote uma vez por versão. */
    private static List<Entry> entries(AlertEcosystem ecosystem, List<Advisory> advisories) {
        Map<String, Entry> entries = new LinkedHashMap<>();
        for (Advisory advisory : advisories) {
            for (Advisory.AffectedPackage affected : advisory.packages()) {
                if (!ecosystem.github().equals(affected.ecosystem())) {
                    continue;
                }
                Entry entry = entries.computeIfAbsent(advisory.id() + "|" + affected.name(),
                        key -> new Entry(advisory, affected.name(), new ArrayList<>()));
                String range = affected.vulnerableRange() == null ? ">= 0" : affected.vulnerableRange();
                if (!entry.ranges().contains(range)) {
                    entry.ranges().add(range);
                }
            }
        }
        return List.copyOf(entries.values());
    }

    private record Entry(Advisory advisory, String name, List<String> ranges) {

        boolean wholePackage() {
            return ranges.stream().anyMatch(CompromisedClassifier::coversWholePackage);
        }

        CompromisedPackage toPackage(Kind kind, PackageHistory history) {
            return new CompromisedPackage(advisory.id(), name, List.copyOf(ranges), kind, advisory.summary(),
                    details(advisory.description()),
                    advisory.publishedAt(), advisory.url(),
                    history == null ? null : history.firstPublished(),
                    history == null ? null : history.versions());
        }
    }
}
