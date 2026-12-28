package com.ielts.platform.business.identity.api;

import jakarta.servlet.http.HttpServletRequest;

/** Resolves a bounded client IP string for rate limiting and audit entries. */
public final class ClientAddress {

    private static final int MAX_LENGTH = 45;

    private ClientAddress() {
    }

    public static String resolve(HttpServletRequest request) {
        String forwarded = firstHeaderValue(request.getHeader("X-Forwarded-For"));
        if (forwarded != null) {
            return truncate(forwarded);
        }
        String realIp = firstHeaderValue(request.getHeader("X-Real-IP"));
        if (realIp != null) {
            return truncate(realIp);
        }
        String remote = request.getRemoteAddr();
        return truncate(remote == null || remote.isBlank() ? "unknown" : remote);
    }

    private static String firstHeaderValue(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        int comma = header.indexOf(',');
        String candidate = (comma >= 0 ? header.substring(0, comma) : header).trim();
        if (candidate.isEmpty() || !candidate.matches("[A-Za-z0-9.:_-]{1,45}")) {
            return null;
        }
        return candidate;
    }

    private static String truncate(String value) {
        return value.length() > MAX_LENGTH ? value.substring(0, MAX_LENGTH) : value;
    }
}
