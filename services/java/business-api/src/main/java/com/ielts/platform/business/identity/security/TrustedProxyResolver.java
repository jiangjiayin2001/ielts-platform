package com.ielts.platform.business.identity.security;

import com.ielts.platform.business.identity.api.ClientAddress;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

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
 *   <li>Header values are parsed as IP literals only, with a strict grammar (see {@link #parseIpv4}
 *       and {@link #parseIpv6}); the parser never touches a name service, so a forged header cannot
 *       cause DNS traffic. A chain longer than {@value #MAX_CHAIN_LENGTH} hops keeps only the
 *       right-most entries.</li>
 *   <li>Configuration is validated at startup. Outside {@code development/dev/local/test} an empty
 *       CIDR list aborts startup instead of silently degrading every client to one rate-limit
 *       bucket; in local environments it falls back to loopback with a WARN.</li>
 * </ol>
 *
 * <p>The Spring-managed instance installs itself into {@link ClientAddress} so that rate limiting
 * and audit logging share exactly one resolution result.
 */
@Component
public class TrustedProxyResolver implements InitializingBean {

    static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";
    static final String REAL_IP_HEADER = "X-Real-IP";
    static final int MAX_CHAIN_LENGTH = 16;
    private static final int MAX_ADDRESS_LENGTH = 45;
    private static final List<String> LOOPBACK_CIDRS = List.of("127.0.0.1/32", "::1/128");
    private static final Set<String> LOCAL_ENVIRONMENTS = Set.of("development", "dev", "local", "test");
    private static final Logger LOG = LoggerFactory.getLogger(TrustedProxyResolver.class);

    private final List<Cidr> trusted;
    private final String environment;

    @Autowired
    public TrustedProxyResolver(TrustedProxyProperties properties,
                                @Value("${app.environment:development}") String environment) {
        this(parse(properties.getCidrs()), environment);
    }

    TrustedProxyResolver(List<Cidr> trusted, String environment) {
        this.trusted = List.copyOf(trusted);
        this.environment = environment == null || environment.isBlank()
                ? "development"
                : environment.trim().toLowerCase(Locale.ROOT);
    }

    /** Resolver that ignores every forwarding header; used as the safe default. */
    public static TrustedProxyResolver denyAll() {
        return new TrustedProxyResolver(List.of(), "local");
    }

    /** Builds an independent resolver, for tests that do not want to boot Spring. */
    public static TrustedProxyResolver of(List<String> cidrs) {
        return new TrustedProxyResolver(parse(cidrs), "local");
    }

    @Override
    public void afterPropertiesSet() {
        if (!trusted.isEmpty()) {
            ClientAddress.install(this);
            return;
        }
        if (LOCAL_ENVIRONMENTS.contains(environment)) {
            LOG.warn("app.security.trusted-proxies.cidrs is empty (app.environment={}): falling back to "
                    + "loopback-only trust. Behind a proxy set APP_TRUSTED_PROXIES (compose) or "
                    + "businessApi.trustedProxies (helm), otherwise every client is rate limited under "
                    + "its socket peer address", environment);
            ClientAddress.install(new TrustedProxyResolver(parse(LOOPBACK_CIDRS), environment));
            return;
        }
        throw new IllegalStateException("app.security.trusted-proxies.cidrs is empty but app.environment="
                + environment + ": refusing to start with forwarding headers disabled, otherwise every "
                + "client would share one IP rate-limit bucket. Set APP_TRUSTED_PROXIES (compose) or "
                + "businessApi.trustedProxies (helm) to the proxy network, e.g. the api-gateway subnet.");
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
        byte[] candidate = literal(address);
        if (candidate == null) {
            return false;
        }
        for (Cidr cidr : trusted) {
            if (cidr.contains(candidate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Normalizes a single address literal, or returns {@code null} when the value is not a valid
     * IPv4/IPv6 literal. Only grammar-based parsing is used here: no host name is ever accepted and
     * no name service is contacted.
     */
    static String normalize(String raw) {
        byte[] octets = literal(raw);
        return octets == null ? null : canonical(octets);
    }

    /** Parses a bare address literal (brackets and {@code %zone} suffixes tolerated) into octets. */
    private static byte[] literal(String raw) {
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
        if (value.isEmpty()) {
            return null;
        }
        return value.indexOf(':') >= 0 ? parseIpv6(value) : parseIpv4(value);
    }

    /**
     * Strict dotted-quad parser: exactly four decimal octets, 0-255, no sign, no whitespace and no
     * leading zeros (which would be octal to some resolvers). Names such as {@code dead.beef} never
     * match, so nothing can be resolved through a name service.
     */
    private static byte[] parseIpv4(String value) {
        String[] parts = value.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        byte[] octets = new byte[4];
        for (int i = 0; i < 4; i++) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 3) {
                return null;
            }
            if (part.length() > 1 && part.charAt(0) == '0') {
                return null;
            }
            int octet = 0;
            for (int j = 0; j < part.length(); j++) {
                char c = part.charAt(j);
                if (c < '0' || c > '9') {
                    return null;
                }
                octet = octet * 10 + (c - '0');
            }
            if (octet > 255) {
                return null;
            }
            octets[i] = (byte) octet;
        }
        return octets;
    }

    /**
     * Strict IPv6 parser: eight 16-bit groups of 1-4 hex digits, at most one {@code ::}
     * compression, and an optional dotted-quad tail (which counts as two groups). Zone identifiers
     * are stripped by {@link #literal(String)}.
     */
    private static byte[] parseIpv6(String value) {
        int compression = value.indexOf("::");
        if (compression >= 0 && value.indexOf("::", compression + 2) >= 0) {
            return null;
        }
        String head = compression >= 0 ? value.substring(0, compression) : value;
        String tail = compression >= 0 ? value.substring(compression + 2) : "";
        List<Integer> headGroups = new ArrayList<>(8);
        if (!parseGroups(head, headGroups, compression < 0)) {
            return null;
        }
        List<Integer> tailGroups = new ArrayList<>(8);
        if (compression >= 0 && !parseGroups(tail, tailGroups, true)) {
            return null;
        }
        int explicit = headGroups.size() + tailGroups.size();
        if (compression < 0) {
            if (explicit != 8) {
                return null;
            }
        } else if (explicit >= 8) {
            return null;
        }
        byte[] octets = new byte[16];
        int index = 0;
        for (Integer group : headGroups) {
            octets[index++] = (byte) (group >> 8);
            octets[index++] = (byte) (group & 0xFF);
        }
        if (compression >= 0) {
            for (int i = explicit; i < 8; i++) {
                octets[index++] = 0;
                octets[index++] = 0;
            }
        }
        for (Integer group : tailGroups) {
            octets[index++] = (byte) (group >> 8);
            octets[index++] = (byte) (group & 0xFF);
        }
        return octets;
    }

    private static boolean parseGroups(String chunk, List<Integer> groups, boolean allowIpv4Tail) {
        if (chunk.isEmpty()) {
            return true;
        }
        String[] parts = chunk.split(":", -1);
        for (int i = 0; i < parts.length; i++) {
            String part = parts[i];
            if (part.isEmpty()) {
                return false;
            }
            if (part.indexOf('.') >= 0) {
                if (!allowIpv4Tail || i != parts.length - 1) {
                    return false;
                }
                byte[] ipv4 = parseIpv4(part);
                if (ipv4 == null) {
                    return false;
                }
                groups.add(((ipv4[0] & 0xFF) << 8) | (ipv4[1] & 0xFF));
                groups.add(((ipv4[2] & 0xFF) << 8) | (ipv4[3] & 0xFF));
                continue;
            }
            if (part.length() > 4) {
                return false;
            }
            int group = 0;
            for (int j = 0; j < part.length(); j++) {
                int digit = Character.digit(part.charAt(j), 16);
                if (digit < 0) {
                    return false;
                }
                group = group * 16 + digit;
            }
            groups.add(group);
        }
        return true;
    }

    /** Formats octets back to the canonical textual form without any name service lookup. */
    private static String canonical(byte[] octets) {
        try {
            return InetAddress.getByAddress(octets).getHostAddress();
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
            byte[] network = literal(addressPart);
            if (network == null) {
                throw new IllegalStateException("app.security.trusted-proxies contains an invalid CIDR: " + raw);
            }
            int maxBits = network.length * 8;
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
            parsed.add(new Cidr(network, prefixBits));
        }
        return parsed;
    }

    private record Cidr(byte[] network, int prefixBits) {

        boolean contains(byte[] candidate) {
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
