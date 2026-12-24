package com.ielts.platform.business.identity.security;

import com.ielts.platform.business.web.ApiError;
import com.ielts.platform.business.web.ApiErrorEnvelope;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Writes the unified {@link ApiErrorEnvelope} from the security filter chain so that
 * authentication/authorization failures never fall back to HTML, redirects, or the default
 * Spring Security error pages.
 */
final class ApiErrorResponseWriter {

    private static final ObjectMapper MAPPER = JsonMapper.builder().build();

    private ApiErrorResponseWriter() {
    }

    static void write(
            HttpServletRequest request,
            HttpServletResponse response,
            int status,
            String code,
            String message
    ) throws IOException {
        ApiError error = new ApiError(code, message, List.of(), SecurityTraceId.current(request));
        byte[] body = MAPPER.writeValueAsBytes(new ApiErrorEnvelope(error));

        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
        response.flushBuffer();
    }
}
