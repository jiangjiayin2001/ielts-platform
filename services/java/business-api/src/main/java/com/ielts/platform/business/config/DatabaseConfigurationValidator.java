package com.ielts.platform.business.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class DatabaseConfigurationValidator implements InitializingBean {

    static final String EXPECTED_USERNAME_PROPERTY = "app.database.expected-username";

    private final Environment environment;

    public DatabaseConfigurationValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        String expectedUsername = environment.getProperty(EXPECTED_USERNAME_PROPERTY);
        if (expectedUsername == null || expectedUsername.isBlank()) {
            throw new IllegalStateException(
                    "Database expected username must be configured explicitly"
            );
        }

        String username = environment.getProperty("spring.datasource.username");
        if (!expectedUsername.equals(username)) {
            throw new IllegalStateException(
                    "Database connection must use the configured account: " + expectedUsername
            );
        }

        String password = environment.getProperty("spring.datasource.password");
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "Database password must be supplied through the configured secret config tree"
            );
        }
    }
}