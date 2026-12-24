package com.ielts.platform.business.admin.domain;

import java.util.Locale;

/**
 * Server-side escaping for the admin {@code query} filter.
 *
 * <p>User input is always bound as a parameter; this helper additionally escapes the LIKE
 * wildcard characters {@code %}, {@code _} and the escape/backslash character so a search
 * term such as {@code %} or {@code _} matches literally instead of acting as a wildcard.
 * The escape character is {@code !} (declared in the SQL {@code ESCAPE '!'} clause) so the
 * behaviour does not depend on MySQL's {@code NO_BACKSLASH_ESCAPES} sql_mode.
 */
public final class LikePattern {

    /** Single-character escape marker used in SQL {@code LIKE ... ESCAPE '!'} clauses. */
    public static final char ESCAPE = '!';

    private LikePattern() {
    }

    /**
     * Escapes {@code !}, {@code %}, {@code _} and {@code \} with the escape marker so the
     * result is safe to embed in a bound {@code LIKE ? ESCAPE '!'} pattern.
     */
    public static String escapeLiteral(String raw) {
        StringBuilder escaped = new StringBuilder(raw.length() + 8);
        for (int i = 0; i < raw.length(); i++) {
            char current = raw.charAt(i);
            if (current == ESCAPE || current == '%' || current == '_' || current == '\\') {
                escaped.append(ESCAPE);
            }
            escaped.append(current);
        }
        return escaped.toString();
    }

    /** Wraps an escaped literal in {@code %} wildcards for a contains match. */
    public static String containsPattern(String raw) {
        return "%" + escapeLiteral(raw) + "%";
    }

    /**
     * Literal, case-insensitive contains check mirroring {@code LOWER(value) LIKE LOWER(?)} with
     * wildcards escaped. Used by the in-memory repository double in tests.
     */
    public static boolean containsIgnoreCase(String value, String literal) {
        if (value == null || literal == null) {
            return false;
        }
        return value.toLowerCase(Locale.ROOT).contains(literal.toLowerCase(Locale.ROOT));
    }
}
