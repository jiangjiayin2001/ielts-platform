package com.ielts.platform.business.web;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class TraceIdSupportTest {

    private static final String TRACE_ATTRIBUTE = TraceIdFilter.class.getName() + ".traceId";

    @AfterEach
    void clearMdc() {
        MDC.remove("trace_id");
    }

    @Test
    void apiResponseOkReadsTraceIdFromMdc() {
        MDC.put("trace_id", "a".repeat(32));

        ApiResponse<String> response = ApiResponse.ok("payload");

        assertThat(response.data()).isEqualTo("payload");
        assertThat(response.meta().traceId()).isEqualTo("a".repeat(32));
    }

    @Test
    void apiResponseOkReturnsEmptyTraceIdWhenMdcIsMissing() {
        ApiResponse<String> response = ApiResponse.ok("payload");

        assertThat(response.meta().traceId()).isEmpty();
    }

    @Test
    void traceIdFallsBackToRequestAttributeWhenMdcIsEmpty() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TRACE_ATTRIBUTE, "b".repeat(32));

        assertThat(TraceIdSupport.currentTraceId(request)).isEqualTo("b".repeat(32));
    }

    @Test
    void traceIdDegradesToEmptyStringWithoutThrowingWhenNoContextExists() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThatCode(() -> TraceIdSupport.currentTraceId(request)).doesNotThrowAnyException();
        assertThat(TraceIdSupport.currentTraceId(request)).isEmpty();
        assertThatCode(() -> TraceIdSupport.currentTraceId(null)).doesNotThrowAnyException();
        assertThat(TraceIdSupport.currentTraceId(null)).isEmpty();
    }

    @Test
    void mdcTakesPrecedenceOverRequestAttribute() {
        MDC.put("trace_id", "c".repeat(32));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TRACE_ATTRIBUTE, "d".repeat(32));

        assertThat(TraceIdSupport.currentTraceId(request)).isEqualTo("c".repeat(32));
    }
}
