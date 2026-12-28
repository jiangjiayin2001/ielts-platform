package com.ielts.platform.business.identity.config;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Typed view of {@code app.security.account.*}: consecutive-login-failure lockout settings.
 * Values are bound from application.yml and validated on startup (thresholds are configuration,
 * never hard-coded in the service layer).
 */
@Component
@Validated
@ConfigurationProperties(prefix = "app.security.account")
public class AccountSecurityProperties {

    /** Failed password attempts before the account is locked. */
    @Min(1)
    private int lockThreshold = 5;

    /** How long a locked account stays locked, in minutes. */
    @Min(1)
    private int lockDurationMinutes = 15;

    public int getLockThreshold() {
        return lockThreshold;
    }

    public void setLockThreshold(int lockThreshold) {
        this.lockThreshold = lockThreshold;
    }

    public int getLockDurationMinutes() {
        return lockDurationMinutes;
    }

    public void setLockDurationMinutes(int lockDurationMinutes) {
        this.lockDurationMinutes = lockDurationMinutes;
    }
}
