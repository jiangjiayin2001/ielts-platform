package com.ielts.platform.business.config;

import org.flywaydb.core.Flyway;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;

@Component
@Profile("migrate-repair")
public class FlywayRepairRunner implements ApplicationRunner {

    private final DataSource dataSource;
    private final Environment environment;

    public FlywayRepairRunner(DataSource dataSource, Environment environment) {
        this.dataSource = dataSource;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        String locations = environment.getProperty(
                "spring.flyway.locations",
                "classpath:db/migration"
        );
        Flyway.configure()
                .dataSource(dataSource)
                .locations(locations)
                .cleanDisabled(true)
                .load()
                .repair();
    }
}