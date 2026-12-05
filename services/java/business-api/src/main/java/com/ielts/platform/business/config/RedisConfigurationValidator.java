package com.ielts.platform.business.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
@Profile("!migrate & !migrate-repair & !schema-wait")
public class RedisConfigurationValidator implements InitializingBean {

    private final Environment environment;

    public RedisConfigurationValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        String password = environment.getProperty("spring.data.redis.password");
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "Redis password must be supplied through the configured secret config tree"
            );
        }
    }
}