package com.ielts.platform.business.admin.domain;

/**
 * Whitelisted sort keys for the student list. The SQL column lives here as a fixed literal so
 * request data is never concatenated into an ORDER BY clause; unknown values are rejected by
 * {@link StudentSort#parse(String)} before any query runs.
 */
public enum StudentSortKey {

    CREATED_AT("createdAt", "u.created_at"),
    LAST_LOGIN_AT("lastLoginAt", "u.last_login_at"),
    DISPLAY_NAME("displayName", "p.display_name");

    private final String apiKey;
    private final String column;

    StudentSortKey(String apiKey, String column) {
        this.apiKey = apiKey;
        this.column = column;
    }

    public String apiKey() {
        return apiKey;
    }

    /** Static, whitelisted column reference suitable for an ORDER BY clause. */
    public String column() {
        return column;
    }

    static StudentSortKey fromApiKey(String key) {
        for (StudentSortKey candidate : values()) {
            if (candidate.apiKey.equals(key)) {
                return candidate;
            }
        }
        return null;
    }
}
