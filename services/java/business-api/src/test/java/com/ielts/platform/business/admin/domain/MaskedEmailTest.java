package com.ielts.platform.business.admin.domain;

import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class MaskedEmailTest {

    /** MaskedEmail pattern from contracts/openapi/platform.yaml. */
    private static final Pattern CONTRACT_PATTERN =
            Pattern.compile("^[^@\\s]{1,64}\\*{3}[^@\\s]{0,64}@[^@\\s]{1,255}$");

    @Test
    void keepsFirstLocalCharacterMaskAndDomain() {
        assertThat(MaskedEmail.mask("learner@example.com")).isEqualTo("l***@example.com");
        assertThat(MaskedEmail.mask("Alice@Example.COM")).isEqualTo("A***@Example.COM");
        assertThat(MaskedEmail.mask("a@b.co")).isEqualTo("a***@b.co");
        assertThat(MaskedEmail.mask("a***@example.com")).isEqualTo("a***@example.com");
    }

    @Test
    void maskedValueAlwaysMatchesFrozenContractPattern() {
        for (String email : new String[]{"learner@example.com", "a@b.co", "x.y+z@sub.domain.org"}) {
            assertThat(MaskedEmail.mask(email)).matches(CONTRACT_PATTERN);
            assertThat(MaskedEmail.mask(email)).doesNotContain(email);
        }
    }

    @Test
    void malformedOrMissingEmailNeverLeaksRawValue() {
        assertThat(MaskedEmail.mask(null)).isNull();
        assertThat(MaskedEmail.mask("no-at-sign")).isEqualTo("***");
        assertThat(MaskedEmail.mask("@example.com")).isEqualTo("***");
        assertThat(MaskedEmail.mask("user@")).isEqualTo("***");
    }

    @Test
    void studentStatusMirrorsFrozenVocabulary() {
        assertThat(StudentStatus.fromDatabase("ACTIVE")).isEqualTo(StudentStatus.ACTIVE);
        assertThat(StudentStatus.fromDatabase("SUSPENDED")).isEqualTo(StudentStatus.SUSPENDED);
        assertThat(StudentStatus.fromDatabase("DISABLED")).isEqualTo(StudentStatus.SUSPENDED);
        assertThat(StudentStatus.ACTIVE.toDatabase()).isEqualTo("ACTIVE");
        assertThat(StudentStatus.SUSPENDED.toDatabase()).isEqualTo("SUSPENDED");
    }
}
