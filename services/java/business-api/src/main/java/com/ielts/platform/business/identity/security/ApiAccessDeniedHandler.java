package com.ielts.platform.business.identity.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;

/**
 * Returns 403 with the unified error envelope when an authenticated principal lacks permission.
 */
public final class ApiAccessDeniedHandler implements AccessDeniedHandler {

    static final String CODE_FORBIDDEN = "FORBIDDEN";
    private static final String MESSAGE_FORBIDDEN = "Access is denied.";

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        ApiErrorResponseWriter.write(request, response, HttpServletResponse.SC_FORBIDDEN, CODE_FORBIDDEN, MESSAGE_FORBIDDEN);
    }
}
