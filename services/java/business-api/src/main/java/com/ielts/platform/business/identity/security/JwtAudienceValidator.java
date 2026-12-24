package com.ielts.platform.business.identity.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

/**
 * Requires the {@code aud} claim to contain the configured audience value.
 */
public final class JwtAudienceValidator implements OAuth2TokenValidator<Jwt> {

    private static final String INVALID_TOKEN_ERROR_CODE = "invalid_token";
    private static final String INVALID_AUDIENCE_MESSAGE = "The aud claim is not valid.";
    private static final String ERROR_URI = "https://tools.ietf.org/html/rfc6750#section-3.1";

    private final String requiredAudience;
    private final OAuth2Error error;

    public JwtAudienceValidator(String requiredAudience) {
        this.requiredAudience = requiredAudience;
        this.error = new OAuth2Error(INVALID_TOKEN_ERROR_CODE, INVALID_AUDIENCE_MESSAGE, ERROR_URI);
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        List<String> audiences = token.getAudience();
        if (audiences != null && audiences.contains(requiredAudience)) {
            return OAuth2TokenValidatorResult.success();
        }
        return OAuth2TokenValidatorResult.failure(error);
    }
}
