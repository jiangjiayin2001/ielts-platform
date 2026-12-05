package com.ielts.platform.business.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.env.ConfigTreePropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseConfigurationValidatorTest {

    @Test
    void acceptsIeltsAppCredentialsFromConfigTree(@TempDir Path configTree) throws Exception {
        Files.writeString(configTree.resolve("spring.datasource.password"), "test-only-password");
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("app.database.expected-username", "ielts_app");
        environment.setProperty("spring.datasource.username", "ielts_app");
        environment.getPropertySources().addFirst(new ConfigTreePropertySource("test-config-tree", configTree));

        assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("test-only-password");
        assertThatCode(() -> new DatabaseConfigurationValidator(environment).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @Test
    void acceptsMigratorOnlyWhenExplicitlyExpected() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("app.database.expected-username", "ielts_migrator");
        environment.setProperty("spring.datasource.username", "ielts_migrator");
        environment.setProperty("spring.datasource.password", "test-only-password");

        assertThatCode(() -> new DatabaseConfigurationValidator(environment).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsMissingExpectedUsername() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("spring.datasource.username", "ielts_app");
        environment.setProperty("spring.datasource.password", "test-only-password");

        assertThatThrownBy(() -> new DatabaseConfigurationValidator(environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expected username");
    }

    @Test
    void rejectsMissingPassword() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("app.database.expected-username", "ielts_app");
        environment.setProperty("spring.datasource.username", "ielts_app");

        assertThatThrownBy(() -> new DatabaseConfigurationValidator(environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Database password must be supplied");
    }

    @Test
    void rejectsRootUsernameForApplicationProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("app.database.expected-username", "ielts_app");
        environment.setProperty("spring.datasource.username", "root");
        environment.setProperty("spring.datasource.password", "test-only-password");

        assertThatThrownBy(() -> new DatabaseConfigurationValidator(environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ielts_app");
    }

    @Test
    void rejectsMigratorUsernameForApplicationProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("app.database.expected-username", "ielts_app");
        environment.setProperty("spring.datasource.username", "ielts_migrator");
        environment.setProperty("spring.datasource.password", "test-only-password");

        assertThatThrownBy(() -> new DatabaseConfigurationValidator(environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ielts_app");
    }
}