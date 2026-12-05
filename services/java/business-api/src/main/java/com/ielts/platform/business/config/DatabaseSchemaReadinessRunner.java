package com.ielts.platform.business.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Profile("schema-wait")
public class DatabaseSchemaReadinessRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;
    private final int maxAttempts;
    private final long delayMillis;

    public DatabaseSchemaReadinessRunner(JdbcTemplate jdbcTemplate, Environment environment) {
        this.jdbcTemplate = jdbcTemplate;
        this.maxAttempts = environment.getProperty("app.schema-wait.max-attempts", Integer.class, 60);
        this.delayMillis = environment.getProperty("app.schema-wait.delay-ms", Long.class, 2000L);
    }

    @Override
    public void run(ApplicationArguments args) throws InterruptedException {
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                Integer count = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1",
                        Integer.class
                );
                if (count != null && count > 0) {
                    return;
                }
            }
            catch (DataAccessException exception) {
                // Migration has not created the history table yet.
            }
            Thread.sleep(delayMillis);
        }
        throw new IllegalStateException("Flyway schema history did not become ready before timeout");
    }
}