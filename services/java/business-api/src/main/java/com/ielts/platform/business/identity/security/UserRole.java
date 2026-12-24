package com.ielts.platform.business.identity.security;

/**
 * The only roles supported by the product after the 2026-12-24 scope change.
 *
 * <p>Role names are defined here only; other classes must reference these enum constants instead
 * of repeating string literals.
 */
public enum UserRole {
    STUDENT,
    ADMIN
}
