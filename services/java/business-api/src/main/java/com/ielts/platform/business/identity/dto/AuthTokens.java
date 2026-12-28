package com.ielts.platform.business.identity.dto;

/** AuthTokens schema from contracts/openapi/platform.yaml. */
public record AuthTokens(
        String accessToken,
        int accessTokenExpiresIn,
        String refreshToken,
        String refreshTokenExpiresAt
) {
}
