package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.domain.AuthException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** T53a: registration, password change and admin initial passwords share {@link PasswordPolicy}. */
class PasswordPolicyTest {

    @Test
    void acceptsAStrongPasswordWithinLengthBounds() {
        assertThatCode(() -> PasswordPolicy.validate("Ielts2026!"))
                .doesNotThrowAnyException();
        // 20 characters is the upper bound and is still accepted.
        assertThatCode(() -> PasswordPolicy.validate("Aa1!" + "x".repeat(16)))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsPasswordShorterThanEightCharactersWithExactLength() {
        assertThatThrownBy(() -> PasswordPolicy.validate("Ab1!xyz"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("VALIDATION_ERROR");
                    assertThat(auth.details().get(0).reason()).isEqualTo("密码需为 8–20 位，你当前输入了 7 位");
                });
    }

    @Test
    void rejectsPasswordLongerThanTwentyCharactersWithExactLength() {
        String tooLong = "Aa1!" + "x".repeat(17); // 21 characters, all character classes present
        assertThatThrownBy(() -> PasswordPolicy.validate(tooLong))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("VALIDATION_ERROR");
                    assertThat(auth.details().get(0).reason()).isEqualTo("密码需为 8–20 位，你当前输入了 21 位");
                });
    }

    @Test
    void rejectsMissingUppercaseLetterAndNamesIt() {
        assertThatThrownBy(() -> PasswordPolicy.validate("ielts2026!"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                    assertThat(auth.getMessage()).startsWith("密码还缺少：大写字母。");
                });
    }

    @Test
    void rejectsMissingLowercaseLetterAndNamesIt() {
        assertThatThrownBy(() -> PasswordPolicy.validate("IELTS2026!"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                    assertThat(auth.getMessage()).startsWith("密码还缺少：小写字母。");
                });
    }

    @Test
    void rejectsMissingDigitAndNamesIt() {
        assertThatThrownBy(() -> PasswordPolicy.validate("IeltsAbc!"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                    assertThat(auth.getMessage()).startsWith("密码还缺少：数字。");
                });
    }

    @Test
    void rejectsMissingSymbolAndNamesIt() {
        assertThatThrownBy(() -> PasswordPolicy.validate("Ielts2026"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("WEAK_PASSWORD");
                    assertThat(auth.getMessage()).startsWith("密码还缺少：英文符号。");
                });
    }

    @Test
    void listsEveryMissingClassAtOnce() {
        assertThatThrownBy(() -> PasswordPolicy.validate("ieltsabc"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).getMessage())
                        .startsWith("密码还缺少：大写字母、数字、英文符号。"));
    }

    @Test
    void rejectsChineseCharactersEvenWhenLongEnough() {
        assertThatThrownBy(() -> PasswordPolicy.validate("Ielts2026!密码"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException auth = (AuthException) ex;
                    assertThat(auth.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(auth.code()).isEqualTo("VALIDATION_ERROR");
                    assertThat(auth.details().get(0).reason()).startsWith("密码只能用英文字母、数字和英文符号");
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

    @Test
    void loginStillAcceptsLegacyPasswordsLongerThanTwentyCharacters() {
        assertThatCode(() -> PasswordPolicy.validateForLogin("Aa1!" + "x".repeat(68)))
                .doesNotThrowAnyException();
    }
}