package com.ielts.platform.business.identity.service;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Process-local token-bucket implementation of {@link AuthRateLimiter}.
 *
 * <p>Production must switch to a Redis-backed implementation (see {@link AuthRateLimiter}).
 * Buckets are keyed by operation + IP and operation + normalized email, with separate
 * failed-login counters so credential stuffing is throttled independently.
 */
@Component
public class InMemoryAuthRateLimiter implements AuthRateLimiter, AutoCloseable {

    private static final double IP_CAPACITY = 20.0;
    private static final double IP_REFILL_PER_SECOND = IP_CAPACITY / 60.0;
    private static final double ACCOUNT_CAPACITY = 10.0;
    private static final double ACCOUNT_REFILL_PER_SECOND = ACCOUNT_CAPACITY / 60.0;
    private static final double FAILED_IP_CAPACITY = 10.0;
    private static final double FAILED_IP_REFILL_PER_SECOND = FAILED_IP_CAPACITY / 900.0;
    private static final double FAILED_ACCOUNT_CAPACITY = 5.0;
    private static final double FAILED_ACCOUNT_REFILL_PER_SECOND = FAILED_ACCOUNT_CAPACITY / 900.0;
    private static final long IDLE_TTL_MILLIS = TimeUnit.HOURS.toMillis(1);
    private static final int MAX_RETRY_AFTER_SECONDS = 3600;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final ScheduledExecutorService cleaner = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "auth-rate-limiter-cleaner");
        thread.setDaemon(true);
        return thread;
    });

    public InMemoryAuthRateLimiter() {
        cleaner.scheduleAtFixedRate(this::cleanup, 5, 5, TimeUnit.MINUTES);
    }

    @Override
    public OptionalInt checkAndConsume(Operation operation, String clientIp, String normalizedEmail, Instant now) {
        String ipKey = operation.name() + ":ip:" + safeKey(clientIp);
        String accountKey = operation.name() + ":account:" + safeKey(normalizedEmail);

        if (operation == Operation.LOGIN) {
            String failureIpKey = "login:fail:ip:" + safeKey(clientIp);
            String failureAccountKey = "login:fail:account:" + safeKey(normalizedEmail);
            OptionalInt failureRetry = firstRetry(
                    peek(failureAccountKey, FAILED_ACCOUNT_CAPACITY, FAILED_ACCOUNT_REFILL_PER_SECOND, now),
                    peek(failureIpKey, FAILED_IP_CAPACITY, FAILED_IP_REFILL_PER_SECOND, now));
            if (failureRetry.isPresent()) {
                return failureRetry;
            }
        }

        OptionalInt ipRetry = peek(ipKey, IP_CAPACITY, IP_REFILL_PER_SECOND, now);
        if (ipRetry.isPresent()) {
            return ipRetry;
        }
        if (normalizedEmail != null && !normalizedEmail.isBlank()) {
            OptionalInt accountRetry = peek(accountKey, ACCOUNT_CAPACITY, ACCOUNT_REFILL_PER_SECOND, now);
            if (accountRetry.isPresent()) {
                return accountRetry;
            }
        }
        consume(ipKey, IP_CAPACITY, IP_REFILL_PER_SECOND, now);
        if (normalizedEmail != null && !normalizedEmail.isBlank()) {
            consume(accountKey, ACCOUNT_CAPACITY, ACCOUNT_REFILL_PER_SECOND, now);
        }
        return OptionalInt.empty();
    }

    @Override
    public void recordFailedLogin(String clientIp, String normalizedEmail, Instant now) {
        consume("login:fail:ip:" + safeKey(clientIp), FAILED_IP_CAPACITY, FAILED_IP_REFILL_PER_SECOND, now);
        consume("login:fail:account:" + safeKey(normalizedEmail),
                FAILED_ACCOUNT_CAPACITY, FAILED_ACCOUNT_REFILL_PER_SECOND, now);
    }

    @Override
    public void resetFailedLogin(String clientIp, String normalizedEmail) {
        buckets.remove("login:fail:ip:" + safeKey(clientIp));
        buckets.remove("login:fail:account:" + safeKey(normalizedEmail));
    }

    /** Test-only reset; production instances share no state. */
    public void reset() {
        buckets.clear();
    }

    @Override
    public void close() {
        cleaner.shutdownNow();
    }

    private void cleanup() {
        long cutoff = System.currentTimeMillis() - IDLE_TTL_MILLIS;
        buckets.entrySet().removeIf(entry -> entry.getValue().lastAccessMillis < cutoff);
    }

    private static String safeKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "unknown";
        }
        return raw.length() > 128 ? raw.substring(0, 128) : raw;
    }

    private OptionalInt peek(String key, double capacity, double refillPerSecond, Instant now) {
        Bucket bucket = buckets.computeIfAbsent(key, ignored -> new Bucket(capacity, now.toEpochMilli()));
        synchronized (bucket) {
            refill(bucket, capacity, refillPerSecond, now.toEpochMilli());
            return retryAfter(bucket, refillPerSecond);
        }
    }

    private void consume(String key, double capacity, double refillPerSecond, Instant now) {
        Bucket bucket = buckets.computeIfAbsent(key, ignored -> new Bucket(capacity, now.toEpochMilli()));
        synchronized (bucket) {
            refill(bucket, capacity, refillPerSecond, now.toEpochMilli());
            if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0;
            }
            bucket.lastAccessMillis = now.toEpochMilli();
        }
    }

    private static void refill(Bucket bucket, double capacity, double refillPerSecond, long nowMillis) {
        long elapsedMillis = Math.max(0L, nowMillis - bucket.lastRefillMillis);
        if (elapsedMillis > 0) {
            bucket.tokens = Math.min(capacity, bucket.tokens + elapsedMillis / 1000.0 * refillPerSecond);
            bucket.lastRefillMillis = nowMillis;
            bucket.lastAccessMillis = nowMillis;
        }
    }

    private static OptionalInt retryAfter(Bucket bucket, double refillPerSecond) {
        if (bucket.tokens >= 1.0) {
            return OptionalInt.empty();
        }
        double seconds = Math.ceil((1.0 - bucket.tokens) / refillPerSecond);
        int bounded = (int) Math.min(MAX_RETRY_AFTER_SECONDS, Math.max(1.0, seconds));
        return OptionalInt.of(bounded);
    }

    private static OptionalInt firstRetry(OptionalInt first, OptionalInt second) {
        return first.isPresent() ? first : second;
    }

    private static final class Bucket {
        private double tokens;
        private long lastRefillMillis;
        private long lastAccessMillis;

        private Bucket(double initialTokens, long nowMillis) {
            this.tokens = initialTokens;
            this.lastRefillMillis = nowMillis;
            this.lastAccessMillis = nowMillis;
        }
    }
}
