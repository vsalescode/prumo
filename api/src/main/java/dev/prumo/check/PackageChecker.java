package dev.prumo.check;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import dev.prumo.integration.ExternalService;
import dev.prumo.integration.ExternalServiceException;
import dev.prumo.integration.MalwareReport;
import dev.prumo.integration.OsvClient;

/**
 * Verifica uma lista de pacotes: para cada nome, pergunta ao registro e ao OSV em paralelo, com um limite de consultas
 * simultâneas e um prazo total, e decide o veredito. O que não chegou no prazo conta como serviço sem resposta.
 */
@Service
public class PackageChecker {

    private static final int MAX_SHOWN = 100;
    private static final Logger log = LoggerFactory.getLogger(PackageChecker.class);

    private final RegistryLookup registry;
    private final OsvClient osv;
    private final PackageVerdicts verdicts;
    private final CheckProperties properties;

    public PackageChecker(RegistryLookup registry, OsvClient osv, PackageVerdicts verdicts,
                          CheckProperties properties) {
        this.registry = registry;
        this.osv = osv;
        this.verdicts = verdicts;
        this.properties = properties;
    }

    /**
     * @param names nomes já separados e sem espaços em volta (quem lê o texto colado faz essa limpeza); um resultado
     *              por nome, na mesma ordem
     * @throws InvalidPackageListException lista vazia, maior que o limite, com nome que o registro não aceita ou
     *                                     com nome repetido (repetido pela forma normalizada, como
     *                                     {@code Typing_Extensions} e {@code typing-extensions}), que só
     *                                     multiplicaria as consultas
     */
    public List<PackageCheck> check(CheckEcosystem ecosystem, List<String> names) {
        if (names == null || names.isEmpty() || names.size() > properties.maxPackages()) {
            throw new InvalidPackageListException("mande de 1 a " + properties.maxPackages() + " nomes");
        }
        Set<String> seen = new HashSet<>();
        for (String name : names) {
            if (!ecosystem.isValidName(name)) {
                throw new InvalidPackageListException("nome inválido: " + shown(name));
            }
            if (!seen.add(ecosystem.normalize(name))) {
                throw new InvalidPackageListException("nome repetido: " + shown(name));
            }
        }

        try (Deadline deadline = new Deadline(properties)) {
            List<Future<Optional<RegistryFacts>>> facts = new ArrayList<>();
            List<Future<List<MalwareReport>>> malware = new ArrayList<>();
            for (String name : names) {
                facts.add(deadline.submit(() -> registry.facts(ecosystem, name)));
                malware.add(deadline.submit(() -> osv.malware(ecosystem.osvName(), name)));
            }
            List<PackageCheck> checks = new ArrayList<>();
            for (int i = 0; i < names.size(); i++) {
                checks.add(verdicts.decide(ecosystem, names.get(i),
                        deadline.await(facts.get(i), ecosystem.registry()),
                        deadline.await(malware.get(i), ExternalService.OSV_CHECK)));
            }
            return checks;
        }
    }

    /** Nome para mensagem de erro, cortado: a entrada vem de fora e pode ter qualquer tamanho. */
    private static String shown(String name) {
        return name == null || name.length() <= MAX_SHOWN ? name : name.substring(0, MAX_SHOWN) + "…";
    }

    /**
     * Executor de uma verificação: limita as consultas simultâneas e corta a espera no prazo total.
     *
     * <p>Passado o prazo, a chamada que já saiu não é interrompida: interromper no meio do HTTP vira falha de rede, que
     * conta no circuito do serviço e abriria o circuito por causa de uma lista grande. Ela termina sozinha e deixa a
     * resposta no cache. A que ainda esperava vez nem sai.
     */
    private static final class Deadline implements AutoCloseable {

        private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
        private final Semaphore permits;
        private final long deadline;
        private final Set<ExternalService> logged = EnumSet.noneOf(ExternalService.class);

        Deadline(CheckProperties properties) {
            this.permits = new Semaphore(properties.maxConcurrentLookups());
            this.deadline = System.nanoTime() + properties.timeout().toNanos();
        }

        <T> Future<T> submit(Callable<T> lookup) {
            return executor.submit(() -> {
                permits.acquire();
                try {
                    if (System.nanoTime() - deadline > 0) {
                        throw new TimeoutException("prazo da verificação passou antes da consulta sair");
                    }
                    return lookup.call();
                } finally {
                    permits.release();
                }
            });
        }

        /**
         * @param service quem responde quando a falha não diz; uma {@link ExternalServiceException} diz qual serviço
         *                falhou, como o de downloads dentro da consulta ao registro
         */
        <T> Lookup<T> await(Future<T> future, ExternalService service) {
            try {
                return Lookup.ok(future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS));
            } catch (TimeoutException e) {
                future.cancel(false);
                return failed(service, "passou do prazo da verificação");
            } catch (ExecutionException e) {
                Throwable cause = e.getCause();
                if (cause instanceof ExternalServiceException external) {
                    return failed(external.service(), String.valueOf(cause.getMessage()));
                }
                if (cause instanceof TimeoutException) {
                    return failed(service, "passou do prazo da verificação");
                }
                // Não é o serviço que falhou: é erro do Prumo. Vai ao log inteiro, mas o pacote ainda sai sem veredito.
                log.error("erro inesperado ao consultar {} na verificação de pacotes", service.displayName(), cause);
                return Lookup.failed(service.displayName());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return failed(service, "verificação interrompida");
            }
        }

        /** Chamado só pela thread da verificação. Cada serviço vai ao log uma vez, mesmo que falhe para todos os nomes. */
        private <T> Lookup<T> failed(ExternalService service, String reason) {
            if (logged.add(service)) {
                log.warn("{} indisponível durante a verificação de pacotes: {}", service.displayName(), reason);
            }
            return Lookup.failed(service.displayName());
        }

        @Override
        public void close() {
            executor.shutdown();
        }
    }
}
