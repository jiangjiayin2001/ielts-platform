package com.ielts.platform.business.identity.service;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.OptionalInt;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryAuthRateLimiterTest {

    private static final Instant BASE = Instant.parse("2026-12-24T08:00:00Z");
    private static final String IP = "203.0.113.1";
    private static final String ACCOUNT = "learner@example.com";

    @Test
    void allowsUpToIpCapacityThenRejectsWithPositiveRetryAfter() {
        try (InMemoryAuthRateLimiter limiter = new InMemoryAuthRateLimiter()) {
            for (int i = 0; i < 20; i++) {
                assertThat(limiter.checkAndConsume(AuthRateLimiter.Operation.LOGIN, IP, "u" + i + "@example.com", BASE))
                        .isEmpty();
            }
            OptionalInt retry = limiter.checkAndConsume(AuthRateLimiter.Operation.LOGIN, IP, "u20@example.com", BASE);
            assertThat(retry).isPresent();
            assertThat(retry.getAsInt()).isGreaterThanOrEqualTo(1);
        }
    }

    @Test
    void accountDimensionIsEnforcedIndependentlyFromIp() {
        try (InMemoryAuthRateLimiter limiter = new InMemoryAuthRateLimiter()) {
            for (int i = 0; i < 10; i++) {
                assertThat(limiter.checkAndConsume(AuthRateLimiter.Operation.REGISTER,
                        "198.51.100." + i, ACCOUNT, BASE)).isEmpty();
            }
            OptionalInt retry = limiter.checkAndConsume(AuthRateLimiter.Operation.REGISTER,
                    "198.51.100.99", ACCOUNT, BASE);
            assertThat(retry).isPresent();
            assertThat(retry.getAsInt()).isGreaterThanOrEqualTo(1);
        }
    }

    @Test
    void failedLoginCounterIsTrackedSeparatelyAndResetOnSuccess() {
        try (InMemoryAuthRateLimiter limiter = new InMemoryAuthRateLimiter()) {
            for (int i = 0; i < 5; i++) {
                assertThat(limiter.checkAndConsume(AuthRateLimiter.Operation.LOGIN,
                        "192.0.2." + i, ACCOUNT, BASE)).isEmpty();
                limiter.recordFailedLogin("192.0.2." + i, ACCOUNT, BASE);
            }
            OptionalInt retry = limiter.checkAndConsume(AuthRateLimiter.Operation.LOGIN,
                    "192.0.2.99", ACCOUNT, BASE);
            assertThat(retry).isPresent();
            assertThat(retry.getAsInt()).isGreaterThanOrEqualTo(1);

            limiter.resetFailedLogin("192.0.2.99", ACCOUNT);
            // Account failure counter is cleared, but the general account bucket still has tokens.
            assertThat(limiter.checkAndConsume(AuthRateLimiter.Operation.LOGIN,
                    "192.0.2.99", ACCOUNT, BASE)).isEmpty();
        }
    }

    @Test
    void tokensRefillAfterCooldown() {
        try (InMemoryAuthRateLimiter limiter = new InMemoryAuthRateLimiter()) {
            for (int i = 0; i < 20; i++) {
                assertThat(limiter.checkAndConsume(
                        AuthRateLimiter.Operation.REFRESH, IP, "u" + i + "@example.com", BASE)).isEmpty();
            }
            assertThat(limiter.checkAndConsume(
                    AuthRateLimiter.Operation.REFRESH, IP, "u20@example.com", BASE)).isPresent();
            // IP refill is 1 token / 3 seconds.
            assertThat(limiter.checkAndConsume(
                    AuthRateLimiter.Operation.REFRESH, IP, "u21@example.com", BASE.plusSeconds(4))).isEmpty();
        }
    }
}
