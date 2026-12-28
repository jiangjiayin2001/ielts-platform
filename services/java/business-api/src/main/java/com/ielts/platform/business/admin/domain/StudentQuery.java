package com.ielts.platform.business.admin.domain;

/**
 * Validated filter criteria shared by the student list, the total count and the CSV export.
 *
 * @param query  trimmed keyword matched against email / masked email / display name; {@code null} when absent
 * @param status optional lifecycle filter; {@code null} when absent
 */
public record StudentQuery(String query, StudentStatus status) {

    public StudentQuery {
        query = query == null || query.isBlank() ? null : query.trim();
    }
}
