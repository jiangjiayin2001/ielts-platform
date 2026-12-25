package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.domain.AuthException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;

import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_WEAK_PASSWORD;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.WEAK_PASSWORD;

/**
 * Single password strength policy shared by registration and password changes.
 *
 * <p>Rules: 8-72 UTF-8 bytes (BCrypt input bound) plus at least one uppercase letter, one
 * lowercase letter, one digit and one symbol. Never duplicate these rules elsewhere.
 */
public final class PasswordPolicy {

    static final int MIN_BYTES = 8;
    static final int MAX_BYTES = 72;
    static final String MESSAGE_BYTE_LENGTH = "密码需 8–72 个字符";
    static final String MESSAGE_CHARSET =
            "密码只能使用英文字母、数字和符号，不要用中文、空格或全角标点";

    private PasswordPolicy() {
    }

    /**
     * Validates a new password (registration and change-password both call this).
     *
     * @throws AuthException VALIDATION_ERROR for a non-ASCII or unusable byte length,
     *                       WEAK_PASSWORD when a required character class is missing
     */
    public static void validate(String raw) {
        if (raw == null) {
            throw AuthException.validation("password", MESSAGE_BYTE_LENGTH);
        }
        if (!isAsciiPrintable(raw)) {
            throw AuthException.validation("password", MESSAGE_CHARSET);
        }
        int byteLength = raw.getBytes(StandardCharsets.UTF_8).length;
        if (byteLength < MIN_BYTES || byteLength > MAX_BYTES) {
            throw AuthException.validation("password", MESSAGE_BYTE_LENGTH);
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSymbol = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else {
                hasSymbol = true;
            }
        }
        if (!hasUpper || !hasLower || !hasDigit || !hasSymbol) {
            throw AuthException.of(HttpStatus.BAD_REQUEST, WEAK_PASSWORD, MESSAGE_WEAK_PASSWORD);
        }
    }

    /**
     * Login only checks the BCrypt upper bound (1-72 bytes); the strength rules apply to
     * choosing a new password, never to verifying an existing one.
     */
    static void validateForLogin(String raw) {
        if (raw == null || raw.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw AuthException.validation("password", MESSAGE_BYTE_LENGTH);
        }
    }

    /** The password alphabet is ASCII printable only: no Chinese, spaces or full-width punctuation. */
    static boolean isAsciiPrintable(String raw) {
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < 0x21 || c > 0x7E) {
                return false;
            }
        }
        return true;
    }
}
