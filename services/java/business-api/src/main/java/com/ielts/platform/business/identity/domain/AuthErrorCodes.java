package com.ielts.platform.business.identity.domain;

/** Frozen M1-1 error codes used by authentication endpoints (docs/05-API-CONTRACTS.md §3.1). */
public final class AuthErrorCodes {

    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS";
    public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String UNAUTHORIZED = "UNAUTHORIZED";
    public static final String TOKEN_EXPIRED = "TOKEN_EXPIRED";
    public static final String TOKEN_REVOKED = "TOKEN_REVOKED";
    public static final String RATE_LIMITED = "RATE_LIMITED";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
    public static final String PASSWORD_UNCHANGED = "PASSWORD_UNCHANGED";
    public static final String WEAK_PASSWORD = "WEAK_PASSWORD";

    public static final String MESSAGE_INVALID_CREDENTIALS = "Invalid email or password.";
    public static final String MESSAGE_UNAUTHORIZED = "Authentication is required.";
    public static final String MESSAGE_TOKEN_EXPIRED = "The refresh token has expired.";
    public static final String MESSAGE_TOKEN_REVOKED = "The refresh token has been revoked.";
    public static final String MESSAGE_EMAIL_ALREADY_EXISTS = "This email is already registered.";
    public static final String MESSAGE_ACCOUNT_LOCKED = "登录失败次数过多，请稍后再试";
    public static final String MESSAGE_PASSWORD_UNCHANGED = "新密码不能和当前密码相同";
    public static final String MESSAGE_WEAK_PASSWORD = "密码需为 8–20 位，且同时包含大写字母、小写字母、数字和英文符号各至少 1 个（例如 Ashore@2026）";
    private AuthErrorCodes() {
    }
}
