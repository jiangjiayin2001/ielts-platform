package com.ielts.platform.gateway.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApplicationEnvironmentValidatorTest {

    @Test
    void validatorIsDeclaredInGatewayConfigPackage() {
        assertThat(ApplicationEnvironmentValidator.class.getPackageName())
                .isEqualTo("com.ielts.platform.gateway.config");
    }

    @ParameterizedTest
    @ValueSource(strings = {"development", "test", "production"})
    void allowedEnvironmentDoesNotThrow(String value) {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.environment", value);

        assertThatCode(() -> new ApplicationEnvironmentValidator(environment).afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"staging", "", "DEVELOPMENT", " development"})
    @NullSource
    void invalidOrMissingEnvironmentThrows(String value) {
        MockEnvironment environment = new MockEnvironment();
        if (value != null) {
            environment.setProperty("app.environment", value);
        }

        assertThatThrownBy(() -> new ApplicationEnvironmentValidator(environment).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("APP_ENV must be one of development, test, or production");
    }
}
