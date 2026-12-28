package com.ielts.platform.business.identity.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Typed view of {@code app.security.trusted-proxies.*}.
 *
 * <p>Only requests whose immediate peer address matches one of these CIDR blocks are allowed to
 * contribute {@code X-Forwarded-For} / {@code X-Real-IP}; every other request is resolved from the
 * socket peer address. Empty list means "trust nobody", which is the safe default.
 */
@Component
@ConfigurationProperties(prefix = "app.security.trusted-proxies")
public class TrustedProxyProperties {

    /** CIDR blocks of the reverse proxies that sit in front of this service. */
    private List<String> cidrs = List.of();

    public List<String> getCidrs() {
        return cidrs;
    }

    public void setCidrs(List<String> cidrs) {
        this.cidrs = cidrs == null ? List.of() : List.copyOf(cidrs);
    }
}
