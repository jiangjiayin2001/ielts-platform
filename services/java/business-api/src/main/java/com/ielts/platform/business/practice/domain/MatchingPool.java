package com.ielts.platform.business.practice.domain;

import java.util.List;
import java.util.Locale;

/**
 * Helpers for {@code MATCHING} pool entries such as {@code "i. Libraries are quiet"} or
 * {@code "A. feature one"}.
 *
 * <p>A pool key is the leading token before the first {@code '.'} (lower-cased, trimmed); an entry
 * without a dot uses the whole entry as its key. Validation and grading share this helper so the
 * accepted answer keys stay identical on both sides.
 */
public final class MatchingPool {

    private MatchingPool() {
    }

    /** Key of one pool entry, or an empty string for a blank entry. */
    public static String keyOf(String entry) {
        if (entry == null) {
            return "";
        }
        String trimmed = entry.strip();
        int dot = trimmed.indexOf('.');
        String head = dot >= 0 ? trimmed.substring(0, dot) : trimmed;
        return head.strip().toLowerCase(Locale.ROOT);
    }

    /** All non-blank keys of a pool in declaration order. */
    public static List<String> keysOf(List<String> pool) {
        if (pool == null) {
            return List.of();
        }
        return pool.stream()
                .filter(entry -> entry != null && !entry.isBlank())
                .map(MatchingPool::keyOf)
                .filter(key -> !key.isEmpty())
                .toList();
    }

    /**
     * Resolves an answer value to a pool key: first as a key ({@code "iii"}, {@code "A"}), then as
     * the full text of a pool entry; otherwise returns the normalized value unchanged so an
     * unknown answer simply fails comparison.
     */
    public static String resolveKey(List<String> pool, String value) {
        if (value == null) {
            return "";
        }
        String normalized = value.strip().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty() || pool == null) {
            return normalized;
        }
        if (keysOf(pool).contains(normalized)) {
            return normalized;
        }
        for (String entry : pool) {
            if (entry != null && entry.strip().toLowerCase(Locale.ROOT).equals(normalized)) {
                return keyOf(entry);
            }
        }
        return normalized;
    }

    /** Whether the candidate answer is one of the pool keys (case-insensitive). */
    public static boolean containsKey(List<String> pool, String candidate) {
        if (candidate == null) {
            return false;
        }
        String normalized = candidate.strip().toLowerCase(Locale.ROOT);
        return !normalized.isEmpty() && keysOf(pool).contains(normalized);
    }
}
