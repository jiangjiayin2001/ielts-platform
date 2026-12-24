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

    public static final String MESSAGE_INVALID_CREDENTIALS = "Invalid email or password.";
    public static final String MESSAGE_UNAUTHORIZED = "Authentication is required.";
    public static final String MESSAGE_TOKEN_EXPIRED = "The refresh token has expired.";
    public static final String MESSAGE_TOKEN_REVOKED = "The refresh token has been revoked.";
    public static final String MESSAGE_EMAIL_ALREADY_EXISTS = "This email is already registered.";

    private AuthErrorCodes() {
    }
}
