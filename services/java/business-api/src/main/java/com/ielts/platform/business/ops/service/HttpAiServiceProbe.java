package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.ops.dto.OpsDependencyDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Probes the writing AI service ({@code GET /health}) for the operations system snapshot.
 *
 * <p>The probe is intentionally cheap and bounded: 1 s connect timeout, 2 s response timeout,
 * one request, no retries. Failures become {@code DOWN} with the exception class name only; the
 * base URL never reaches the response. An answer slower than {@code SLOW_MILLIS} is reported as
 * {@code DEGRADED} so an operator sees a slow dependency before it turns into timeouts.
 */
@Component
public class HttpAiServiceProbe implements OpsAiProbe {

    static final String NAME = "ai-service";
    private static final long SLOW_MILLIS = 1500L;
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(1);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(2);
    private static final String HEALTH_PATH = "/health";

    private final String baseUrl;
    private final HttpClient client;

    public HttpAiServiceProbe(@Value("${app.writing.ai.base-url:http://ai-service:8000}") String baseUrl) {
        this.baseUrl = baseUrl;
        this.client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    }

    @Override
    public OpsDependencyDto probe() {
        long started = System.nanoTime();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + HEALTH_PATH))
                    .timeout(REQUEST_TIMEOUT)
                    .GET()
                    .build();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            long elapsedMs = Math.max(0L, System.nanoTime() - started) / 1_000_000L;
            if (response.statusCode() != 200) {
                return new OpsDependencyDto(
                        NAME, "DOWN", elapsedMs, "健康检查返回 HTTP " + response.statusCode());
            }
            if (elapsedMs >= SLOW_MILLIS) {
                return new OpsDependencyDto(
                        NAME, "DEGRADED", elapsedMs, "响应偏慢，耗时 " + elapsedMs + "ms");
            }
            return new OpsDependencyDto(
                    NAME, "UP", elapsedMs, "健康检查通过，耗时 " + elapsedMs + "ms");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new OpsDependencyDto(NAME, "DOWN", elapsedMillis(started), "探测被中断");
        } catch (RuntimeException | java.io.IOException ex) {
            return new OpsDependencyDto(
                    NAME, "DOWN", elapsedMillis(started), "无法连接：" + ex.getClass().getSimpleName());
        }
    }

    private static long elapsedMillis(long startedNanos) {
        return Math.max(0L, System.nanoTime() - startedNanos) / 1_000_000L;
    }
}
