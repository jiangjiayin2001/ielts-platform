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
    public static final String ADMIN_PAPERS = "/api/v1/admin/papers/**";
    public static final String ADMIN_PRACTICE = "/api/v1/admin/practice/**";
    public static final String ADMIN_VOCABULARY = "/api/v1/admin/vocabulary/**";
    public static final String PRACTICE_PREFIX = "/api/v1/practice/**";
    public static final String VOCABULARY_PREFIX = "/api/v1/vocabulary/**";
    public static final String PAPERS_PREFIX = "/api/v1/papers/**";
    /** Paper attempts use their own prefix so no path overlaps {@code /api/v1/papers/**}. */
    public static final String PAPER_SESSIONS_PREFIX = "/api/v1/paper-sessions/**";
    public static final String GOALS = "/api/v1/goals";
    public static final String DASHBOARD = "/api/v1/dashboard";
    /** Writing reviews are learner-only: the review always belongs to the caller. */
    public static final String WRITING_PREFIX = "/api/v1/writing/**";

    private SecurityPaths() {
    }
}
