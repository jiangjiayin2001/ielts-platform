package com.ielts.platform.business.admin.practice.domain;

/**
 * Content licensing state of a question set (V12 {@code question_sets.license_status} CHECK
 * vocabulary). Mirrors the database constraint exactly.
 */
public enum AdminPracticeLicenseStatus {
    LICENSED,
    INTERNAL,
    UNRATED
}
