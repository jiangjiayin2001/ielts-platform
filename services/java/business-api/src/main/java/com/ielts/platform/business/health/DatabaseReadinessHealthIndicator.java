package com.ielts.platform.business.health;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicInteger;

@Component("databaseReadiness")
public class DatabaseReadinessHealthIndicator implements HealthIndicator {

    private final JdbcTemplate jdbcTemplate;
    private final AtomicInteger databaseReady = new AtomicInteger();

    public DatabaseReadinessHealthIndicator(JdbcTemplate jdbcTemplate, MeterRegistry meterRegistry) {
        this.jdbcTemplate = jdbcTemplate;
        Gauge.builder("ielts_database_ready", databaseReady, AtomicInteger::get)
                .description("Whether the Business API can complete a database SELECT 1")
                .register(meterRegistry);
    }

    @Override
    public Health health() {
        try {
            Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            boolean ready = Integer.valueOf(1).equals(result);
            databaseReady.set(ready ? 1 : 0);
            return ready ? Health.up().build() : Health.down().build();
        }
        catch (DataAccessException exception) {
            databaseReady.set(0);
            return Health.down().build();
        }
    }
}