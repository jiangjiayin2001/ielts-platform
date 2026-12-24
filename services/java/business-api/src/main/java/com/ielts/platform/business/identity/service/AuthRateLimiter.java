package com.ielts.platform.business.identity.service;

import java.time.Instant;
import java.util.OptionalInt;

/**
 * Rate limiting for anonymous authentication endpoints (IP + account dual dimension, with
 * a separate counter for failed login attempts).
 *
 * <p>Current implementation is an in-process token bucket. 生产切 Redis 实现：
 * 多实例部署时应替换为基于 Redis 的原子令牌桶/滑动窗口，以共享 IP 与账号维度计数。
 */
public interface AuthRateLimiter {

    enum Operation {
        REGISTER, LOGIN, REFRESH
    }

    /**
     * Checks and consumes one token for the IP and account dimensions.
     *
     * @return retry-after seconds (>= 1) when rejected, empty when allowed
     */
    OptionalInt checkAndConsume(Operation operation, String clientIp, String normalizedEmail, Instant now);

    /** Consumes one token from the dedicated failed-login counters. */
    void recordFailedLogin(String clientIp, String normalizedEmail, Instant now);

    /** Clears the dedicated failed-login counters after a successful authentication. */
    void resetFailedLogin(String clientIp, String normalizedEmail);
}
