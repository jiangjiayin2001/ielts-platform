package com.ielts.platform.gateway;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class TraceIdGlobalFilter implements GlobalFilter, Ordered {

    public static final String HEADER_NAME = "X-Request-Id";
    public static final String TRACE_HEADER_NAME = "X-Trace-Id";
    public static final String REQUEST_ID_ATTRIBUTE = TraceIdGlobalFilter.class.getName() + ".requestId";
    public static final String TRACE_ID_ATTRIBUTE = TraceIdGlobalFilter.class.getName() + ".traceId";

    private static final Logger LOGGER = LoggerFactory.getLogger(TraceIdGlobalFilter.class);
    private static final Pattern VALID_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._:-]{1,128}$");
    private static final Pattern VALID_TRACE_ID = Pattern.compile("^[A-Fa-f0-9]{16}([A-Fa-f0-9]{16})?$");

    private final String environment;

    public TraceIdGlobalFilter(Environment environment) {
        this.environment = environment.getProperty("app.environment", "development");
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startedAt = System.nanoTime();
        String requestId = resolveRequestId(exchange.getRequest().getHeaders().getFirst(HEADER_NAME));
        String traceId = resolveTraceId(exchange.getRequest().getHeaders().getFirst(TRACE_HEADER_NAME));
        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getURI().getPath();

        exchange.getAttributes().put(REQUEST_ID_ATTRIBUTE, requestId);
        exchange.getAttributes().put(TRACE_ID_ATTRIBUTE, traceId);

        ServerHttpRequest mutatedRequest = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    headers.set(HEADER_NAME, requestId);
                    headers.set(TRACE_HEADER_NAME, traceId);
                    headers.set("X-Environment", environment);
                })
                .build();

        ServerHttpResponse response = exchange.getResponse();
        response.getHeaders().set(HEADER_NAME, requestId);
        response.getHeaders().set(TRACE_HEADER_NAME, traceId);
        response.beforeCommit(() -> {
            response.getHeaders().set(HEADER_NAME, requestId);
            response.getHeaders().set(TRACE_HEADER_NAME, traceId);
            return Mono.empty();
        });



        MDC.put("request_id", requestId);
        MDC.put("trace_id", traceId);
        MDC.put("method", method);
        MDC.put("path", path);

        return chain.filter(exchange.mutate().request(mutatedRequest).build())
                .doFinally(signal -> {
                    HttpStatusCode status = response.getStatusCode();
                    long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            
            
                    MDC.put("request_id", requestId);
                    MDC.put("trace_id", traceId);
                    MDC.put("method", method);
                    MDC.put("path", path);
                    MDC.put("status", status == null ? "0" : Integer.toString(status.value()));
                    MDC.put("duration_ms", Long.toString(durationMs));
                    if (status != null && status.is5xxServerError()) {
                        MDC.put("error_code", "HTTP_5XX");
                    }
                    else if (status != null && status.is4xxClientError()) {
                        MDC.put("error_code", "HTTP_4XX");
                    }
                    LOGGER.info("http_request");


                    MDC.remove("request_id");
                    MDC.remove("trace_id");
                    MDC.remove("method");
                    MDC.remove("path");
                    MDC.remove("status");
                    MDC.remove("duration_ms");
                    MDC.remove("error_code");
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private static String resolveRequestId(String candidate) {
        if (candidate != null && VALID_REQUEST_ID.matcher(candidate).matches()) {
            return candidate;
        }
        return UUID.randomUUID().toString();
    }

    private static String resolveTraceId(String candidate) {
        if (candidate != null && VALID_TRACE_ID.matcher(candidate).matches()) {
            return candidate.toLowerCase();
        }
        return UUID.randomUUID().toString().replace("-", "");
    }
}