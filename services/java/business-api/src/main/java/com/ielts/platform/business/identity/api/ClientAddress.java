package com.ielts.platform.business.identity.api;

import com.ielts.platform.business.identity.security.TrustedProxyResolver;
import jakarta.servlet.http.HttpServletRequest;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Resolves a bounded client IP string for rate limiting and audit entries.
 *
 * <p>The decision itself lives in {@link TrustedProxyResolver}: forwarding headers are only honored
 * when the socket peer is a configured trusted proxy. This class keeps the historical static entry
 * point so that rate limiting, audit logging and ops request auditing all observe the same value;
 * before Spring installs the managed resolver the safe default ("trust nobody") applies.
 */
public final class ClientAddress {

    private static final AtomicReference<TrustedProxyResolver> RESOLVER =
            new AtomicReference<>(TrustedProxyResolver.denyAll());

    private ClientAddress() {
    }

    public static String resolve(HttpServletRequest request) {
        return RESOLVER.get().resolve(request);
    }

    /** Called by the Spring-managed {@link TrustedProxyResolver} exactly once at startup. */
    public static void install(TrustedProxyResolver resolver) {
        RESOLVER.set(resolver == null ? TrustedProxyResolver.denyAll() : resolver);
    }

    /** Restores the safe default; intended for tests that boot several application contexts. */
    public static void reset() {
        RESOLVER.set(TrustedProxyResolver.denyAll());
    }
}
