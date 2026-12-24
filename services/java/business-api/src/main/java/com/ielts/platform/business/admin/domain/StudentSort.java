package com.ielts.platform.business.admin.domain;

/**
 * Parsed sort instruction for the student list: a whitelisted {@link StudentSortKey} plus
 * direction, matching the frozen {@code sort} parameter (e.g. {@code -createdAt}).
 */
public record StudentSort(StudentSortKey key, boolean descending) {

    public static final String DEFAULT_API_VALUE = "-createdAt";

    private static final String DESCENDING_PREFIX = "-";

    /**
     * Parses the frozen whitelist: createdAt, -createdAt, lastLoginAt, -lastLoginAt,
     * displayName, -displayName. A missing value falls back to {@code -createdAt}; every value
     * outside the whitelist raises {@link IllegalArgumentException}.
     */
    public static StudentSort parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return defaultSort();
        }
        String value = raw.strip();
        boolean descending = value.startsWith(DESCENDING_PREFIX);
        String keyPart = descending ? value.substring(DESCENDING_PREFIX.length()) : value;
        StudentSortKey key = StudentSortKey.fromApiKey(keyPart);
        if (key == null) {
            throw new IllegalArgumentException("Unsupported sort key");
        }
        return new StudentSort(key, descending);
    }

    public static StudentSort defaultSort() {
        return new StudentSort(StudentSortKey.CREATED_AT, true);
    }

    /** Whitelisted SQL column for ORDER BY; never derived from raw request text. */
    public String column() {
        return key.column();
    }

    /** SQL direction keyword derived from the boolean, never from raw request text. */
    public String direction() {
        return descending ? "DESC" : "ASC";
    }
}
