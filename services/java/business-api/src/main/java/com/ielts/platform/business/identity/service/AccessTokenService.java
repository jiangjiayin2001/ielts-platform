package com.ielts.platform.business.identity.service;

import com.ielts.platform.business.identity.security.JwtProperties;
import com.ielts.platform.business.identity.security.UserRole;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Signs HS256 access tokens matching the frozen contract: claims sub, role, jti, iat, exp,
 * iss=ielts-platform, aud=ielts-web. There is deliberately no tid claim.
 */
@Service
public class AccessTokenService {

    private final JwtProperties properties;
    private final JwtEncoder encoder;

    public AccessTokenService(JwtProperties properties) {
        this.properties = properties;
        SecretKey key = new SecretKeySpec(
                properties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.encoder = NimbusJwtEncoder.withSecretKey(key).build();
    }

    public long accessTtlSeconds() {
        return properties.getAccessTtlSeconds();
    }

    public String issue(UUID userId, UserRole role, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.getIssuer())
                .subject(userId.toString())
                .audience(List.of(properties.getAudience()))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(properties.getAccessTtlSeconds()))
                .claim(properties.getRoleClaim(), role.name())
                .claim("jti", UUID.randomUUID().toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
