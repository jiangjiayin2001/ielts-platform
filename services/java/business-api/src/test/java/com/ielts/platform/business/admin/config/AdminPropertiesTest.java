package com.ielts.platform.business.admin.config;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AdminPropertiesTest {

    @Test
    void bindsDefaultMaxAndExportLimitsFromConfiguration() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.admin.page-size.default", "7")
                .withProperty("app.admin.page-size.max", "50")
                .withProperty("app.admin.export.max-rows", "123");

        AdminProperties properties = Binder.get(environment)
                .bind("app.admin", Bindable.of(AdminProperties.class))
                .get();

        assertThat(properties.getPageSize().getDefault()).isEqualTo(7);
        assertThat(properties.getPageSize().getMax()).isEqualTo(50);
        assertThat(properties.getExport().getMaxRows()).isEqualTo(123);
    }

    @Test
    void defaultsMatchTheFrozenContractWhenNotOverridden() {
        AdminProperties properties = new AdminProperties();

        assertThat(properties.getPageSize().getDefault()).isEqualTo(20);
        assertThat(properties.getPageSize().getMax()).isEqualTo(100);
        assertThat(properties.getExport().getMaxRows()).isEqualTo(5000);
    }

    @Test
    void validationRejectsOutOfRangeOrContradictoryLimits() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        AdminProperties tooBigPageSize = new AdminProperties();
        tooBigPageSize.getPageSize().setMax(500);
        Set<ConstraintViolation<AdminProperties>> pageSizeViolations = validator.validate(tooBigPageSize);
        assertThat(pageSizeViolations).isNotEmpty();

        AdminProperties zeroExport = new AdminProperties();
        zeroExport.getExport().setMaxRows(0);
        assertThat(validator.validate(zeroExport)).isNotEmpty();

        AdminProperties contradictory = new AdminProperties();
        contradictory.getPageSize().setDefault(30);
        contradictory.getPageSize().setMax(5);
        assertThat(validator.validate(contradictory))
                .anySatisfy(violation -> assertThat(violation.getPropertyPath().toString())
                        .contains("defaultWithinMax"));
    }
}
