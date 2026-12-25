package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.domain.AuthException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** T53a: registration and password change share the single {@link PasswordPolicy} rules. */
class PasswordPolicyTest {

    @Test
    void acceptsAStrongPasswordWithinByteBounds() {
        assertThatCode(() -> PasswordPolicy.validate("Ielts2026!"))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsPasswordShorterThanEightBytes() {
        assertThatThrownBy(() -> PasswordPolicy.validate("Ab1!xyz"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("VALIDATION_ERROR");
                });
    }

    @Test
    void rejectsPasswordLongerThanSeventyTwoBytes() {
        String tooLong = "Aa1!" + "x".repeat(70);
        assertThatThrownBy(() -> PasswordPolicy.validate(tooLong))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("VALIDATION_ERROR");
                });
    }

    @Test
    void rejectsMissingUppercaseLetter() {
        assertThatThrownBy(() -> PasswordPolicy.validate("ielts2026!"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                });
    }

    @Test
    void rejectsMissingLowercaseLetter() {
        assertThatThrownBy(() -> PasswordPolicy.validate("IELTS2026!"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                });
    }

    @Test
    void rejectsMissingDigit() {
        assertThatThrownBy(() -> PasswordPolicy.validate("IeltsAbc!"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                });
    }

    @Test
    void rejectsMissingSymbol() {
        assertThatThrownBy(() -> PasswordPolicy.validate("Ielts2026"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                });
    }

    @Test
    void rejectsChineseCharactersEvenWhenLongEnough() {
        assertThatThrownBy(() -> PasswordPolicy.validate("Ielts2026!密码"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("VALIDATION_ERROR");
                });
    }

    @Test
    void rejectsSpacesAndFullWidthPunctuation() {
        assertThatThrownBy(() -> PasswordPolicy.validate("Ielts 2026!"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).code()).isEqualTo("VALIDATION_ERROR"));
        assertThatThrownBy(() -> PasswordPolicy.validate("Ielts2026！"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).code()).isEqualTo("VALIDATION_ERROR"));
    }
}
