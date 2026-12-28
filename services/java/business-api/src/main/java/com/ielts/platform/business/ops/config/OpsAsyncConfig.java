package com.ielts.platform.business.ops.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Bounded executor for operations events. Request threads only enqueue a task; the database
 * write happens on an {@code ops-event-*} thread. When the queue is full the oldest task is
 * discarded because monitoring must never slow down or fail a business request.
 */
@Configuration
public class OpsAsyncConfig {

    public static final String EXECUTOR_BEAN_NAME = "opsEventExecutor";

    @Bean(name = EXECUTOR_BEAN_NAME)
    public ThreadPoolTaskExecutor opsEventExecutor(OpsMonitorProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(properties.getQueueCapacity());
        executor.setThreadNamePrefix("ops-event-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardOldestPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(2);
        return executor;
    }
}
