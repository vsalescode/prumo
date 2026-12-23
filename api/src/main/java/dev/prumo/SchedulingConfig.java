package dev.prumo;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * Agendador das tarefas periódicas: atualização dos alertas, atualização das versões e keep-alive.
 *
 * <p>Com threads virtuais ligadas, o Spring Boot usa um agendador que roda toda tarefa {@code fixedDelay} na mesma
 * thread, uma depois da outra, e ignora {@code spring.task.scheduling.pool.size}. A atualização das versões faz 15
 * chamadas seguidas ao endoflife.date e seguraria a dos alertas. Uma thread por tarefa deixa cada uma no seu ritmo,
 * e o {@code fixedDelay} continua impedindo que duas rodadas da mesma tarefa se sobreponham.
 */
@Configuration(proxyBeanMethods = false)
public class SchedulingConfig {

    /** Uma por tarefa agendada. Ao criar uma tarefa nova, aumente. */
    static final int SCHEDULED_JOBS = 3;

    @Bean
    ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(SCHEDULED_JOBS);
        scheduler.setThreadNamePrefix("agendador-");
        return scheduler;
    }
}
