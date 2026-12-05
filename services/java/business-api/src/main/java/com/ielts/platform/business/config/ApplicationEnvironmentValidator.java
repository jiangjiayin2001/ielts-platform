package com.ielts.platform.business.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class ApplicationEnvironmentValidator implements InitializingBean {

    private static final Set<String> ALLOWED_ENVIRONMENTS =
            Set.of("development", "test", "production");

    private final Environment environment;

    public ApplicationEnvironmentValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        String value = environment.getProperty("app.environment");
        if (value == null || !ALLOWED_ENVIRONMENTS.contains(value)) {
            throw new IllegalStateException(
                    "APP_ENV must be one of development, test, or production"
            );
        }
    }
}