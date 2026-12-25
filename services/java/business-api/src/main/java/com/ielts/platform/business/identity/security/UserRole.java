package com.ielts.platform.business.identity.security;

/**
 * The three roles supported by the product: learner, administrator and operations.
 *
 * <p>Boundary: {@link #STUDENT} only uses the learner product, {@link #ADMIN} manages business
 * data (students, question banks), and {@link #OPS} manages the technical side only (logs,
 * metrics, health). One role never implies another.
 *
 * <p>Role names are defined here only; other classes must reference these enum constants instead
 * of repeating string literals.
 */
public enum UserRole {
    STUDENT,
    ADMIN,
    OPS
}
