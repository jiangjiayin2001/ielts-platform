package com.ielts.platform.business.health;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

@Component
@ConditionalOnProperty(name = "app.redis.monitor.enabled", havingValue = "true", matchIfMissing = true)
public class RedisAvailabilityMonitor {

    private final RedisConnectionFactory connectionFactory;
    private final AtomicInteger redisAvailable = new AtomicInteger();

    public RedisAvailabilityMonitor(RedisConnectionFactory connectionFactory, MeterRegistry meterRegistry) {
        this.connectionFactory = connectionFactory;
        Gauge.builder("ielts_redis_available", redisAvailable, AtomicInteger::get)
                .description("Whether the Business API can authenticate and ping Redis")
                .register(meterRegistry);
    }

    @Scheduled(initialDelayString = "${app.redis.monitor.initial-delay-ms:10000}",
            fixedDelayString = "${app.redis.monitor.interval-ms:10000}")
    public void checkAvailability() {
        try (RedisConnection connection = connectionFactory.getConnection()) {
            String response = connection.ping();
            redisAvailable.set("PONG".equalsIgnoreCase(response) ? 1 : 0);
        }
        catch (RuntimeException exception) {
            redisAvailable.set(0);
        }
    }
}