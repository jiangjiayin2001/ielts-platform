package com.ielts.platform.gateway;

import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;

@Component
@Order(-2)
public class GatewayErrorWebExceptionHandler implements ErrorWebExceptionHandler {

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();

        if (response.isCommitted() || !exchange.getRequest().getURI().getPath().startsWith("/api/")) {
            return Mono.error(ex);
        }

        String traceId = exchange.getAttributeOrDefault(
                TraceIdGlobalFilter.REQUEST_ID_ATTRIBUTE,
                java.util.UUID.randomUUID().toString()
        );

        response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.getHeaders().set(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getHeaders().set(TraceIdGlobalFilter.HEADER_NAME, traceId);

        String body = """
                {"error":{"code":"SERVICE_UNAVAILABLE","message":"The service is temporarily unavailable.","details":[],"traceId":"%s"}}
                """.formatted(traceId);

        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }
}