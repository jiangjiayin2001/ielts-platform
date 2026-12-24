package com.ielts.platform.business.identity.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;

/**
 * Returns 401 with the unified error envelope. An expired JWT maps to {@code TOKEN_EXPIRED};
 * every other token failure (missing, malformed, bad signature, wrong issuer/audience) maps to
 * {@code UNAUTHORIZED}. Never logs or echoes the token.
 */
public final class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

    static final String CODE_UNAUTHORIZED = "UNAUTHORIZED";
    static final String CODE_TOKEN_EXPIRED = "TOKEN_EXPIRED";

    private static final String MESSAGE_UNAUTHORIZED = "Authentication is required.";
    private static final String MESSAGE_TOKEN_EXPIRED = "The access token has expired.";

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        boolean expired = JwtFailureInspector.isExpiredToken(authException);
        String code = expired ? CODE_TOKEN_EXPIRED : CODE_UNAUTHORIZED;
        String message = expired ? MESSAGE_TOKEN_EXPIRED : MESSAGE_UNAUTHORIZED;

        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        ApiErrorResponseWriter.write(request, response, HttpServletResponse.SC_UNAUTHORIZED, code, message);
    }
}
