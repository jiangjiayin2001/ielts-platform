package com.ielts.platform.business.ops.domain;

import java.util.regex.Pattern;

/**
 * Path helpers for operations monitoring.
 *
 * <p>Request paths carry identifiers (UUIDs and numeric ids), so aggregating the "slowest
 * endpoint" over raw paths would treat every record as a different endpoint. {@link #normalize}
 * replaces UUID segments with {@code {id}} and pure numeric segments with {@code {n}} while
 * leaving every other segment untouched.
 */
public final class OpsPaths {

    private static final Pattern UUID_SEGMENT = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final Pattern NUMERIC_SEGMENT = Pattern.compile("^\\d+$");
    private static final String MONITORED_PREFIX = "/api/v1/";
    private static final String OPS_PREFIX = "/api/v1/ops/";
    private static final String HEALTH_PATH = "/api/v1/health";

    private OpsPaths() {
    }

    /**
     * Returns the normalised form of {@code rawPath}, or {@code null} when it is null or blank.
     */
    public static String normalize(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            return null;
        }
        String[] segments = rawPath.split("/", -1);
        StringBuilder normalized = new StringBuilder(rawPath.length());
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) {
                normalized.append('/');
            }
            String segment = segments[i];
            if (UUID_SEGMENT.matcher(segment).matches()) {
                normalized.append("{id}");
            } else if (NUMERIC_SEGMENT.matcher(segment).matches()) {
                normalized.append("{n}");
            } else {
                normalized.append(segment);
            }
        }
        return normalized.toString();
    }

    /**
     * Whether a request path should be recorded at all: only business {@code /api/v1/} paths,
     * never the operations endpoints themselves (otherwise querying events would create more
     * events) and never the health probe.
     */
    public static boolean isMonitorable(String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            return false;
        }
        if (!rawPath.startsWith(MONITORED_PREFIX)) {
            return false;
        }
        if (rawPath.startsWith(OPS_PREFIX)) {
            return false;
        }
        return !HEALTH_PATH.equals(rawPath);
    }
}
