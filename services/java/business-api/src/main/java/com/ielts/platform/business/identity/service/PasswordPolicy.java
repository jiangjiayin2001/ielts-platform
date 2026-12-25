package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.domain.AuthException;
import org.springframework.http.HttpStatus;

import java.util.ArrayList;
import java.util.List;

import static com.ielts.platform.business.identity.domain.AuthErrorCodes.MESSAGE_WEAK_PASSWORD;
import static com.ielts.platform.business.identity.domain.AuthErrorCodes.WEAK_PASSWORD;

/**
 * Single password strength policy shared by registration, password changes and admin-issued
 * initial passwords.
 *
 * <p>Rules for choosing a new password: 8-20 ASCII printable characters (letters, digits and
 * English symbols, no Chinese / spaces / full-width punctuation) plus at least one uppercase
 * letter, one lowercase letter, one digit and one symbol. Every rejection names exactly what is
 * wrong so the learner never has to guess. Never duplicate these rules elsewhere.
 */
public final class PasswordPolicy {

    static final int MIN_LENGTH = 8;
    static final int MAX_LENGTH = 20;
    /** BCrypt only reads the first 72 bytes; login keeps accepting legacy passwords up to that. */
    static final int MAX_LOGIN_BYTES = 72;

    static final String RULE_SUMMARY =
            "密码需为 8–20 位，且同时包含大写字母、小写字母、数字和英文符号各至少 1 个（例如 Ashore@2026）";
    static final String MESSAGE_EMPTY = "请输入密码。" + RULE_SUMMARY;
    static final String MESSAGE_CHARSET =
            "密码只能用英文字母、数字和英文符号（如 ! @ # $ %），不能用中文、空格或全角标点";
    static final String MESSAGE_LOGIN_TOO_LONG = "密码长度超出上限，请确认是否输入正确";

    private PasswordPolicy() {
    }

    /**
     * Validates a new password (registration, change-password and generated initial passwords).
     *
     * @throws AuthException VALIDATION_ERROR with a concrete reason for empty input, non-ASCII
     *                       characters or a length outside 8-20; WEAK_PASSWORD listing the missing
     *                       character classes when a required class is absent
     */
    public static void validate(String raw) {
        if (raw == null || raw.isEmpty()) {
            throw AuthException.validation("password", MESSAGE_EMPTY);
        }
        if (!isAsciiPrintable(raw)) {
            throw AuthException.validation("password", MESSAGE_CHARSET);
        }
        int length = raw.length();
        if (length < MIN_LENGTH || length > MAX_LENGTH) {
            throw AuthException.validation(
                    "password",
                    "密码需为 " + MIN_LENGTH + "–" + MAX_LENGTH + " 位，你当前输入了 " + length + " 位"
            );
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSymbol = false;
        for (int i = 0; i < length; i++) {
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
        List<String> missing = new ArrayList<>();
        if (!hasUpper) {
            missing.add("大写字母");
        }
        if (!hasLower) {
            missing.add("小写字母");
        }
        if (!hasDigit) {
            missing.add("数字");
        }
        if (!hasSymbol) {
            missing.add("英文符号");
        }
        if (!missing.isEmpty()) {
            throw AuthException.of(
                    HttpStatus.BAD_REQUEST,
                    WEAK_PASSWORD,
                    "密码还缺少：" + String.join("、", missing) + "。" + RULE_SUMMARY
            );
        }
    }

    /**
     * Login only checks non-empty and the BCrypt upper bound (72 bytes); the strength rules apply
     * to choosing a new password, never to verifying an existing one.
     */
    static void validateForLogin(String raw) {
        if (raw == null || raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_LOGIN_BYTES) {
            throw AuthException.validation("password", MESSAGE_LOGIN_TOO_LONG);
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