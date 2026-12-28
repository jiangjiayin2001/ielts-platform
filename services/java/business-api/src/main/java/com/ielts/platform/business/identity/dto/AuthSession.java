package com.ielts.platform.business.identity.dto;

/** AuthSession schema from contracts/openapi/platform.yaml. */
public record AuthSession(
        UserSummary user,
        String accessToken,
        int accessTokenExpiresIn,
        String refreshToken,
        String refreshTokenExpiresAt,
        boolean mustChangePassword
) {
}
