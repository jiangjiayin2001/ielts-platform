package com.ielts.platform.business.identity.security;

import com.ielts.platform.business.identity.api.ClientAddress;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

/**
 * Resolves the real client address without trusting client-controlled forwarding headers.
 *
 * <p>Rules:
 * <ol>
 *   <li>The socket peer ({@link HttpServletRequest#getRemoteAddr()}) is the only address that is
 *       trusted when it does not match {@code app.security.trusted-proxies.cidrs}.</li>
 *   <li>{@code X-Forwarded-For} is only read when the peer is a trusted proxy. The chain is walked
 *       right-to-left and the first hop that is not itself a trusted proxy wins, so a client that
 *       prepends its own entries to the header cannot change the result.</li>
 *   <li>{@code X-Real-IP} is only read when the peer is a trusted proxy and no usable
 *       {@code X-Forwarded-For} chain is present.</li>
 *   <li>Unparsable values are ignored (never resolved through DNS), and a chain longer than
 *       {@value #MAX_CHAIN_LENGTH} hops keeps only the right-most entries.</li>
 * </ol>
 *
 * <p>The Spring-managed instance installs itself into {@link ClientAddress} on startup so that rate
 * limiting and audit logging share exactly one resolution result.
 */
@Component
public class TrustedProxyResolver implements InitializingBean {

    static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";
    static final String REAL_IP_HEADER = "X-Real-IP";
    static final int MAX_CHAIN_LENGTH = 16;
    private static final int MAX_ADDRESS_LENGTH = 45;
    private static final Logger LOG = LoggerFactory.getLogger(TrustedProxyResolver.class);

    private final List<Cidr> trusted;

    @Autowired
    public TrustedProxyResolver(TrustedProxyProperties properties) {
        this(parse(properties.getCidrs()));
    }

    private TrustedProxyResolver(List<Cidr> trusted) {
        this.trusted = List.copyOf(trusted);
    }

    /** Resolver that ignores every forwarding header; used as the safe default. */
    public static TrustedProxyResolver denyAll() {
        return new TrustedProxyResolver(List.of());
    }

    /** Builds an independent resolver, for tests that do not want to boot Spring. */
    public static TrustedProxyResolver of(List<String> cidrs) {
        return new TrustedProxyResolver(parse(cidrs));
    }

    @Override
    public void afterPropertiesSet() {
        if (trusted.isEmpty()) {
            LOG.warn("app.security.trusted-proxies.cidrs is empty: X-Forwarded-For/X-Real-IP will be "
                    + "ignored and every request will be rate limited under its socket peer address");
        }
        ClientAddress.install(this);
    }

    public String resolve(HttpServletRequest request) {
        String peer = normalize(request.getRemoteAddr());
        if (peer == null) {
            return "unknown";
        }
        if (!isTrusted(peer)) {
            return peer;
        }
        List<String> chain = forwardedChain(request.getHeader(FORWARDED_FOR_HEADER));
        if (chain.isEmpty()) {
            String realIp = normalize(request.getHeader(REAL_IP_HEADER));
            return realIp == null ? peer : realIp;
        }
        for (int i = chain.size() - 1; i >= 0; i--) {
            String hop = chain.get(i);
            if (!isTrusted(hop)) {
                return hop;
            }
        }
        return chain.get(0);
    }

    private static List<String> forwardedChain(String header) {
        if (header == null || header.isBlank()) {
            return List.of();
        }
        String[] parts = header.split(",");
        List<String> hops = new ArrayList<>(parts.length);
        for (String part : parts) {
            String normalized = normalize(part);
            if (normalized != null) {
                hops.add(normalized);
            }
        }
        if (hops.size() <= MAX_CHAIN_LENGTH) {
            return hops;
        }
        return hops.subList(hops.size() - MAX_CHAIN_LENGTH, hops.size());
    }

    private boolean isTrusted(String address) {
        InetAddress parsed = toAddress(address);
        if (parsed == null) {
            return false;
        }
        for (Cidr cidr : trusted) {
            if (cidr.contains(parsed)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Normalizes a single address literal. Returns {@code null} for anything that is not an IP
     * literal; host names are rejected before any name service lookup so a forged header can never
     * trigger DNS traffic.
     */
    static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty() || value.length() > MAX_ADDRESS_LENGTH) {
            return null;
        }
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        int zoneIndex = value.indexOf('%');
        if (zoneIndex >= 0) {
            value = value.substring(0, zoneIndex);
        }
        if (!value.matches("[0-9a-fA-F:.]+") || (!value.contains(".") && !value.contains(":"))) {
            return null;
        }
        InetAddress parsed = toAddress(value);
        return parsed == null ? null : parsed.getHostAddress();
    }

    private static InetAddress toAddress(String value) {
        try {
            InetAddress address = InetAddress.getByName(value);
            if (address instanceof Inet4Address || address instanceof Inet6Address) {
                return address;
            }
            return null;
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    private static List<Cidr> parse(List<String> cidrs) {
        List<Cidr> parsed = new ArrayList<>();
        if (cidrs == null) {
            return parsed;
        }
        for (String raw : cidrs) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String spec = raw.trim();
            int slash = spec.indexOf('/');
            String addressPart = slash >= 0 ? spec.substring(0, slash) : spec;
            String normalized = normalize(addressPart);
            if (normalized == null) {
                throw new IllegalStateException("app.security.trusted-proxies contains an invalid CIDR: " + raw);
            }
            InetAddress address = toAddress(normalized);
            int maxBits = address.getAddress().length * 8;
            int prefixBits = maxBits;
            if (slash >= 0) {
                try {
                    prefixBits = Integer.parseInt(spec.substring(slash + 1).trim());
                } catch (NumberFormatException ex) {
                    throw new IllegalStateException(
                            "app.security.trusted-proxies contains an invalid prefix length: " + raw, ex);
                }
            }
            if (prefixBits < 0 || prefixBits > maxBits) {
                throw new IllegalStateException("app.security.trusted-proxies prefix out of range: " + raw);
            }
            parsed.add(new Cidr(address.getAddress(), prefixBits));
        }
        return parsed;
    }

    private record Cidr(byte[] network, int prefixBits) {

        boolean contains(InetAddress address) {
            byte[] candidate = address.getAddress();
            if (candidate.length != network.length) {
                return false;
            }
            int remaining = prefixBits;
            for (int i = 0; i < candidate.length && remaining > 0; i++) {
                int mask = remaining >= 8 ? 0xFF : (0xFF << (8 - remaining)) & 0xFF;
                if ((candidate[i] & mask) != (network[i] & mask)) {
                    return false;
                }
                remaining -= 8;
            }
            return true;
        }
    }
}
