package com.ielts.platform.business.identity.security;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Fails fast at startup when the HS256 signing secret is missing, too short, or still the
 * repository development default outside the development environment.
 *
 * <p>Error messages never include the configured secret value.
 */
@Component
public class JwtSecretValidator implements InitializingBean {

    /** Mirrors the development fallback declared in application.yml; never accepted outside development. */
    static final String DEVELOPMENT_DEFAULT_SECRET =
            "dev-only-hs256-secret-do-not-use-in-prod-0123456789";

    private static final String DEVELOPMENT = "development";
    private static final int MIN_SECRET_BYTES = 32;

    private final Environment environment;

    public JwtSecretValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        String secret = environment.getProperty("app.security.jwt.secret");
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.security.jwt.secret must be configured");
        }
        int secretBytes = secret.getBytes(StandardCharsets.UTF_8).length;
        if (secretBytes < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "app.security.jwt.secret must be at least " + MIN_SECRET_BYTES
                            + " UTF-8 bytes for HS256");
        }
        String currentEnvironment = environment.getProperty("app.environment", DEVELOPMENT);
        if (!DEVELOPMENT.equals(currentEnvironment) && DEVELOPMENT_DEFAULT_SECRET.equals(secret)) {
            throw new IllegalStateException(
                    "app.security.jwt.secret must not use the development default outside development");
        }
        requireText(environment.getProperty("app.security.jwt.issuer"), "app.security.jwt.issuer");
        requireText(environment.getProperty("app.security.jwt.audience"), "app.security.jwt.audience");
        Long accessTtlSeconds = environment.getProperty(
                "app.security.jwt.access-ttl-seconds", Long.class);
        if (accessTtlSeconds == null || accessTtlSeconds <= 0) {
            throw new IllegalStateException("app.security.jwt.access-ttl-seconds must be positive");
        }
    }

    private static void requireText(String value, String propertyName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(propertyName + " must be configured");
        }
    }
}
