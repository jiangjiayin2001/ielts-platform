package com.ielts.platform.business.identity.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Typed view of {@code app.security.jwt.*}. Values are bound from application.yml and may be
 * overridden by environment variables ({@code JWT_HS256_SECRET} in particular).
 */
@Component
@ConfigurationProperties(prefix = "app.security.jwt")
public class JwtProperties {

    /** Default claim name for the role; overridden by {@code app.security.jwt.role-claim}. */
    public static final String DEFAULT_ROLE_CLAIM = "role";

    private String secret;
    private String issuer;
    private String audience;
    private long accessTtlSeconds;
    private String roleClaim = DEFAULT_ROLE_CLAIM;

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public String getAudience() {
        return audience;
    }

    public void setAudience(String audience) {
        this.audience = audience;
    }

    public long getAccessTtlSeconds() {
        return accessTtlSeconds;
    }

    public void setAccessTtlSeconds(long accessTtlSeconds) {
        this.accessTtlSeconds = accessTtlSeconds;
    }

    public String getRoleClaim() {
        return roleClaim == null || roleClaim.isBlank() ? DEFAULT_ROLE_CLAIM : roleClaim;
    }

    public void setRoleClaim(String roleClaim) {
        this.roleClaim = roleClaim;
    }
}
