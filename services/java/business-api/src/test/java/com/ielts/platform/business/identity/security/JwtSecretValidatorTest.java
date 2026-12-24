package com.ielts.platform.business.identity.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import static org.assertj.core.api.Assertions.assertThat;

class JwtSecretValidatorTest {

    private static final String DEVELOPMENT_DEFAULT_SECRET = JwtSecretValidator.DEVELOPMENT_DEFAULT_SECRET;
    private static final String PRODUCTION_SECRET =
            "prod-hs256-secret-injected-by-secret-manager-0123456789abcdef";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(ValidatorConfiguration.class)
            .withPropertyValues(
                    "app.security.jwt.issuer=ielts-platform",
                    "app.security.jwt.audience=ielts-web",
                    "app.security.jwt.access-ttl-seconds=900");

    @Test
    void rejectsSecretShorterThan32Utf8BytesAtStartup() {
        runner.withPropertyValues(
                        "app.environment=development",
                        "app.security.jwt.secret=too-short-secret")
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = rootCause(context.getStartupFailure());
                    assertThat(root).isInstanceOf(IllegalStateException.class);
                    assertThat(root.getMessage()).contains("32").doesNotContain("too-short-secret");
                });
    }

    @Test
    void rejectsMissingSecretAtStartup() {
        runner.withPropertyValues("app.environment=development")
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = rootCause(context.getStartupFailure());
                    assertThat(root).isInstanceOf(IllegalStateException.class);
                    assertThat(root.getMessage()).contains("must be configured");
                });
    }

    @Test
    void rejectsDevelopmentDefaultSecretOutsideDevelopment() {
        runner.withPropertyValues(
                        "app.environment=production",
                        "app.security.jwt.secret=" + DEVELOPMENT_DEFAULT_SECRET)
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = rootCause(context.getStartupFailure());
                    assertThat(root).isInstanceOf(IllegalStateException.class);
                    assertThat(root.getMessage())
                            .contains("outside development")
                            .doesNotContain(DEVELOPMENT_DEFAULT_SECRET);
                });
    }

    @Test
    void acceptsDevelopmentDefaultSecretInDevelopment() {
        runner.withPropertyValues(
                        "app.environment=development",
                        "app.security.jwt.secret=" + DEVELOPMENT_DEFAULT_SECRET)
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void acceptsStrongNonDefaultSecretInProduction() {
        runner.withPropertyValues(
                        "app.environment=production",
                        "app.security.jwt.secret=" + PRODUCTION_SECRET)
                .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void countsUtf8BytesRatherThanCharacters() {
        String multiByteSecret = "密钥安全".repeat(4); // 16 chars, 48 UTF-8 bytes
        runner.withPropertyValues(
                        "app.environment=test",
                        "app.security.jwt.secret=" + multiByteSecret)
                .run(context -> assertThat(context).hasNotFailed());
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    @Configuration(proxyBeanMethods = false)
    static class ValidatorConfiguration {

        @Bean
        JwtSecretValidator jwtSecretValidator(Environment environment) {
            return new JwtSecretValidator(environment);
        }
    }
}
