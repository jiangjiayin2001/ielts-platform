package com.ielts.platform.business.identity.security;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.JwtValidationException;

/**
 * Classifies bearer-token authentication failures without parsing free-form exception messages.
 *
 * <p>How Spring Security 7.2 (verified against spring-security-oauth2-jose 7.2.0 bytecode) surfaces
 * JWT failures:
 * <ul>
 *   <li>Malformed token / signature mismatch: {@code NimbusJwtDecoder} throws {@code BadJwtException};
 *       {@code JwtAuthenticationProvider} wraps it into {@code InvalidBearerTokenException} whose cause
 *       is that {@code BadJwtException} (not a {@code JwtValidationException}).</li>
 *   <li>Issuer / audience / timestamp violations: the validators produce
 *       {@code OAuth2Error(code="invalid_token", description=...)}; the decoder throws
 *       {@code JwtValidationException} carrying those errors, and the provider wraps it into
 *       {@code InvalidBearerTokenException} (cause = {@code JwtValidationException}).</li>
 *   <li>Expiry: Spring Security 7.2's {@code JwtTimestampValidator} emits exactly one error with
 *       code {@code "invalid_token"} and description {@code "Jwt expired at <instant>"}
 *       ({@code "Jwt used before <instant>"} is the nbf violation and is NOT treated as expired).</li>
 * </ul>
 *
 * <p>Note: {@code JwtValidationException} does not expose a structured claim name such as
 * {@code exp} in this version (there is no Nimbus {@code JwtClaimValidationFailed} in the chain),
 * so expiry is detected by matching the structured {@link OAuth2Error} produced by the timestamp
 * validator, scoped to the {@code JwtValidationException#getErrors()} collection rather than the
 * top-level exception message.
 */
final class JwtFailureInspector {

    private static final String INVALID_TOKEN_ERROR_CODE = "invalid_token";
    private static final String TIMESTAMP_EXPIRED_PREFIX = "Jwt expired at ";

    private JwtFailureInspector() {
    }

    static boolean isExpiredToken(AuthenticationException exception) {
        Throwable cause = exception == null ? null : exception.getCause();
        while (cause != null) {
            if (cause instanceof JwtValidationException validationException) {
                for (OAuth2Error error : validationException.getErrors()) {
                    if (isExpiryError(error)) {
                        return true;
                    }
                }
            }
            cause = cause.getCause();
        }
        return false;
    }

    private static boolean isExpiryError(OAuth2Error error) {
        return INVALID_TOKEN_ERROR_CODE.equals(error.getErrorCode())
                && error.getDescription() != null
                && error.getDescription().startsWith(TIMESTAMP_EXPIRED_PREFIX);
    }
}
