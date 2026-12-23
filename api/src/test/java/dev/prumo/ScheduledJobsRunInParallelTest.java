package dev.prumo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * As tarefas agendadas (alertas, versões, keep-alive) não podem esperar umas pelas outras: a atualização das
 * versões faz 15 chamadas seguidas e, num agendador de uma thread só, seguraria a dos alertas. Sobe só o
 * agendamento do Spring Boot, com o application.yml e o agendador do Prumo, e confere que duas tarefas lentas
 * começam juntas. Sem o {@link SchedulingConfig}, a segunda começa só quando a primeira termina.
 */
@SpringBootTest(classes = { SchedulingConfig.class, ScheduledJobsRunInParallelTest.SlowJobs.class })
class ScheduledJobsRunInParallelTest {

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ImportAutoConfiguration(TaskSchedulingAutoConfiguration.class)
    static class SlowJobs {

        final Map<String, Instant> started = new ConcurrentHashMap<>();
        final CountDownLatch bothStarted = new CountDownLatch(2);

        @Scheduled(fixedDelay = 60_000, initialDelay = 0)
        void first() throws InterruptedException {
            run("first");
        }

        @Scheduled(fixedDelay = 60_000, initialDelay = 0)
        void second() throws InterruptedException {
            run("second");
        }

        private void run(String name) throws InterruptedException {
            started.putIfAbsent(name, Instant.now());
            bothStarted.countDown();
            Thread.sleep(2_000);
        }
    }

    @Autowired
    private SlowJobs jobs;

    @Test
    void aSlowJobDoesNotHoldTheOthers() throws InterruptedException {
        assertThat(jobs.bothStarted.await(5, TimeUnit.SECONDS)).isTrue();

        Duration gap = Duration.between(jobs.started.get("first"), jobs.started.get("second")).abs();
        assertThat(gap).isLessThan(Duration.ofSeconds(1));
    }
}
