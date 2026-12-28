package com.ielts.platform.business.identity.security;

import com.ielts.platform.business.identity.api.ClientAddress;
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

    // --- T100-R1: strict literal grammar, no name service involved ---

    @Test
    void hostNamesAreNeverAcceptedEvenWhenTheyLookHexadecimal() {
        assertThat(TrustedProxyResolver.normalize("dead.beef")).isNull();
        assertThat(TrustedProxyResolver.normalize("cafe.beef")).isNull();
        assertThat(TrustedProxyResolver.normalize("example.com")).isNull();
        assertThat(TrustedProxyResolver.normalize("localhost")).isNull();
        assertThat(TrustedProxyResolver.normalize("ip6-localhost")).isNull();
    }

    @Test
    void malformedIpv4IsRejected() {
        assertThat(TrustedProxyResolver.normalize("1.2.3")).isNull();
        assertThat(TrustedProxyResolver.normalize("1.2.3.4.5")).isNull();
        assertThat(TrustedProxyResolver.normalize("256.1.1.1")).isNull();
        assertThat(TrustedProxyResolver.normalize("1.2.3.256")).isNull();
        assertThat(TrustedProxyResolver.normalize("1.2.3.04")).isNull();
        assertThat(TrustedProxyResolver.normalize("1.2.3.-4")).isNull();
        assertThat(TrustedProxyResolver.normalize("1.2.3.")).isNull();
        assertThat(TrustedProxyResolver.normalize("1.2.3.4:80")).isNull();
        assertThat(TrustedProxyResolver.normalize("0x7f.0.0.1")).isNull();
    }

    @Test
    void malformedIpv6IsRejected() {
        assertThat(TrustedProxyResolver.normalize("::gggg")).isNull();
        assertThat(TrustedProxyResolver.normalize("1:2:3:4:5:6:7:8:9")).isNull();
        assertThat(TrustedProxyResolver.normalize("1::2::3")).isNull();
        assertThat(TrustedProxyResolver.normalize("12345::1")).isNull();
        assertThat(TrustedProxyResolver.normalize("1:2:3:4:5:6:7::8")).isNull();
        assertThat(TrustedProxyResolver.normalize("1.2.3.4::")).isNull();
        assertThat(TrustedProxyResolver.normalize("::1.2.3.256")).isNull();
        assertThat(TrustedProxyResolver.normalize(":1:2:3:4:5:6:7")).isNull();
        assertThat(TrustedProxyResolver.normalize(":::")).isNull();
    }

    @Test
    void validLiteralsKeepTheirCanonicalForm() {
        assertThat(TrustedProxyResolver.normalize("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(TrustedProxyResolver.normalize("0.0.0.0")).isEqualTo("0.0.0.0");
        assertThat(TrustedProxyResolver.normalize("255.255.255.255")).isEqualTo("255.255.255.255");
        assertThat(TrustedProxyResolver.normalize("2001:db8::1")).isEqualTo("2001:db8:0:0:0:0:0:1");
        assertThat(TrustedProxyResolver.normalize("[::1]")).isEqualTo("0:0:0:0:0:0:0:1");
        assertThat(TrustedProxyResolver.normalize("fe80::1%eth0")).isEqualTo("fe80:0:0:0:0:0:0:1");
        assertThat(TrustedProxyResolver.normalize("::ffff:203.0.113.7")).isNotNull();
        assertThat(TrustedProxyResolver.normalize("::")).isEqualTo("0:0:0:0:0:0:0:0");
    }

    @Test
    void hostNameHopsInForwardedForAreDropped() {
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Forwarded-For", "dead.beef, 198.51.100.5, example.com");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.5");
    }

    @Test
    void hostNameOnlyChainFallsBackToPeer() {
        MockHttpServletRequest request = request("172.19.0.2");
        request.addHeader("X-Forwarded-For", "dead.beef, example.com");

        assertThat(resolver.resolve(request)).isEqualTo("172.19.0.2");
    }

    @Test
    void cidrEntriesMustAlsoBeLiterals() {
        assertThatThrownBy(() -> TrustedProxyResolver.of(List.of("dead.beef/32")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid CIDR");
        assertThatThrownBy(() -> TrustedProxyResolver.of(List.of("example.com/8")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid CIDR");
        assertThatThrownBy(() -> TrustedProxyResolver.of(List.of("1.2.3.4.5/24")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("invalid CIDR");
    }

    // --- T100-R2: startup policy for missing configuration ---

    @Test
    void nonLocalEnvironmentWithoutTrustedProxiesFailsFast() {
        TrustedProxyResolver production =
                new TrustedProxyResolver(List.of(), "production");
        assertThatThrownBy(production::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.security.trusted-proxies.cidrs is empty")
                .hasMessageContaining("businessApi.trustedProxies");

        TrustedProxyResolver staging = new TrustedProxyResolver(List.of(), "staging");
        assertThatThrownBy(staging::afterPropertiesSet)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.environment=staging");
    }

    @Test
    void localEnvironmentWithoutTrustedProxiesFallsBackToLoopbackOnly() {
        MockHttpServletRequest fromLoopback = request("127.0.0.1");
        fromLoopback.addHeader("X-Forwarded-For", "203.0.113.9");
        MockHttpServletRequest fromRemote = request("198.51.100.9");
        fromRemote.addHeader("X-Forwarded-For", "203.0.113.9");

        new TrustedProxyResolver(List.of(), "development").afterPropertiesSet();
        assertThat(ClientAddress.resolve(fromLoopback)).isEqualTo("203.0.113.9");
        assertThat(ClientAddress.resolve(fromRemote)).isEqualTo("198.51.100.9");

        ClientAddress.install(TrustedProxyResolver.of(List.of("127.0.0.1/32", "::1/128")));
        assertThat(ClientAddress.resolve(fromLoopback)).isEqualTo("203.0.113.9");
    }
}
