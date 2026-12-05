package com.ielts.platform.gateway;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.main.web-application-type=reactive"
)
class GatewayUnavailableTest {

    private static final String REQUEST_ID_HEADER = TraceIdGlobalFilter.HEADER_NAME;
    private static final int UNAVAILABLE_PORT = findUnavailablePort();

    @DynamicPropertySource
    static void gatewayProperties(DynamicPropertyRegistry registry) {
        registry.add("BUSINESS_API_URL", () -> "http://127.0.0.1:" + UNAVAILABLE_PORT);
    }

    @Value("${local.server.port}")
    private int port;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + port)
                .build();
    }

    @Test
    void unavailableBusinessApiReturnsUnified503WithoutInternalDetails() {
        String requestId = "unavailable-request-123";

        EntityExchangeResult<String> result = webTestClient.get()
                .uri("/api/v1/health")
                .header(REQUEST_ID_HEADER, requestId)
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().valueEquals(REQUEST_ID_HEADER, requestId)
                .expectHeader().valueEquals(HttpHeaders.CACHE_CONTROL, "no-store")
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody(String.class)
                .returnResult();

        String body = result.getResponseBody();
        Map<String, Object> root = JsonPath.read(body, "$");
        Map<String, Object> error = JsonPath.read(body, "$.error");

        assertThat(root).containsOnlyKeys("error");
        assertThat(error).containsOnlyKeys("code", "message", "details", "traceId");
        assertThat(error.get("code")).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(error.get("message")).isEqualTo("The service is temporarily unavailable.");
        assertThat(error.get("details")).isEqualTo(java.util.List.of());
        assertThat(error.get("traceId")).isEqualTo(requestId);

        assertThat(body)
                .doesNotContain("127.0.0.1")
                .doesNotContain("8081")
                .doesNotContain("Connection refused")
                .doesNotContain("Exception")
                .doesNotContain("stack");
    }

    @Test
    void readinessStaysUpWhenBusinessApiIsUnavailable() {
        webTestClient.get()
                .uri("/actuator/health/readiness")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.details").doesNotExist();
    }

    private static int findUnavailablePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to allocate an unavailable test port", ex);
        }
    }
}