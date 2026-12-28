package com.ielts.platform.business.identity.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for T100: the client address must only come from the socket peer unless that peer is a
 * configured trusted proxy, and a trusted chain must be walked from the right.
 */
class TrustedProxyResolverTest {

    private static final List<String> TRUSTED = List.of("127.0.0.1/32", "::1/128", "172.16.0.0/12");

    private final TrustedProxyResolver resolver = TrustedProxyResolver.of(TRUSTED);

    @Test
    void untrustedPeerIgnoresSpoofedForwardedFor() {
        MockHttpServletRequest request = request("198.51.100.9");
        request.addHeader("X-Forwarded-For", "1.2.3.4");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.9");
    }

    @Test
    void untrustedPeerIgnoresSpoofedRealIpHeader() {
        MockHttpServletRequest request = request("198.51.100.9");
        request.addHeader("X-Real-IP", "1.2.3.4");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.9");
    }

    @Test
    void trustedPeerWithSingleForwardedHopUsesThatHop() {
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Forwarded-For", "203.0.113.7");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void trustedChainIsWalkedFromTheRightSoLeftmostSpoofIsIgnored() {
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Forwarded-For", "1.2.3.4, 203.0.113.55, 172.19.0.2");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.55");
    }

    @Test
    void trustedChainSkipsEveryTrustedHop() {
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Forwarded-For", "10.0.0.5, 172.18.0.9, 172.19.0.2");

        assertThat(resolver.resolve(request)).isEqualTo("10.0.0.5");
    }

    @Test
    void unparsableHopsAreDroppedWithoutDnsLookup() {
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Forwarded-For", "unknown, attacker.example.com, 203.0.113.9");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.9");
    }

    @Test
    void trustedPeerWithoutHeadersFallsBackToPeer() {
        MockHttpServletRequest request = request("172.19.0.2");

        assertThat(resolver.resolve(request)).isEqualTo("172.19.0.2");
    }

    @Test
    void trustedPeerUsesRealIpOnlyWhenForwardedForIsAbsent() {
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Real-IP", "203.0.113.11");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.11");
    }

    @Test
    void ipv6ClientBehindIpv6LoopbackProxyIsPreserved() {
        MockHttpServletRequest request = request("0:0:0:0:0:0:0:1");
        request.addHeader("X-Forwarded-For", "2001:db8::1");

        assertThat(resolver.resolve(request)).isEqualTo("2001:db8:0:0:0:0:0:1");
    }

    @Test
    void overlyLongChainKeepsOnlyRightmostHops() {
        StringBuilder header = new StringBuilder();
        for (int i = 1; i <= 20; i++) {
            if (i > 1) {
                header.append(", ");
            }
            header.append("10.0.").append(i).append(".1");
        }
        header.append(", 203.0.113.20");
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Forwarded-For", header.toString());

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.20");
    }

    @Test
    void denyAllTrustsNobody() {
        MockHttpServletRequest request = request("198.51.100.9");
        request.addHeader("X-Forwarded-For", "203.0.113.7");

        assertThat(TrustedProxyResolver.denyAll().resolve(request)).isEqualTo("198.51.100.9");
    }

    @Test
    void invalidCidrFailsFastAtStartup() {
        assertThatThrownBy(() -> TrustedProxyResolver.of(List.of("not-a-cidr")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid CIDR");
        assertThatThrownBy(() -> TrustedProxyResolver.of(List.of("10.0.0.0/33")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("out of range");
    }

    private static MockHttpServletRequest request(String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        return request;
    }
}
