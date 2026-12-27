package com.ielts.platform.business.practice.domain;

/**
 * Licensing state of a question set or exam paper (V12/V15 {@code license_status} CHECK
 * vocabulary). Mirrors the database constraint exactly.
 */
public enum PaperLicenseStatus {
    LICENSED,
    INTERNAL,
    UNRATED
}
