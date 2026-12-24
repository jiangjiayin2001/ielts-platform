package com.ielts.platform.business.identity.security;

/**
 * Centralized HTTP path constants used by the security filter chain.
 *
 * <p>The allow-list is a code-reviewed security boundary and is deliberately not externalized to
 * {@code application.yml} or environment variables.
 */
public final class SecurityPaths {

    public static final String HEALTH = "/api/v1/health";
    public static final String ACTUATOR_HEALTH = "/actuator/health";
    public static final String ACTUATOR_HEALTH_SUBPATHS = "/actuator/health/**";
    public static final String AUTH_REGISTER = "/api/v1/auth/register";
    public static final String AUTH_LOGIN = "/api/v1/auth/login";
    public static final String AUTH_REFRESH = "/api/v1/auth/refresh";
    public static final String ADMIN_PREFIX = "/api/v1/admin/**";
    public static final String ADMIN_PRACTICE = "/api/v1/admin/practice/**";
    public static final String PRACTICE_PREFIX = "/api/v1/practice/**";

    private SecurityPaths() {
    }
}
