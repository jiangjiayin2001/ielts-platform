package com.ielts.platform.gateway;

import com.ielts.platform.gateway.config.ApplicationEnvironmentValidator;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionLocator;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.EntityExchangeResult;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayApplicationTest {

    private static final String REQUEST_ID_HEADER = TraceIdGlobalFilter.HEADER_NAME;
    private static final String TRACE_ID_HEADER = TraceIdGlobalFilter.TRACE_HEADER_NAME;
    private static final String VALID_REQUEST_ID_PATTERN = "^[A-Za-z0-9._:-]{1,128}$";
    private static final String VALID_TRACE_ID_PATTERN = "^[a-f0-9]{32}$";
    private static final String DOWNSTREAM_RESPONSE_HEADER = "downstream-must-not-override";
    private static final AtomicReference<String> LAST_RECEIVED_REQUEST_ID = new AtomicReference<>();
    private static final AtomicReference<String> LAST_RECEIVED_TRACE_ID = new AtomicReference<>();

    private static DisposableServer businessStub;

    @DynamicPropertySource
    static void gatewayProperties(DynamicPropertyRegistry registry) {
        businessStub = HttpServer.create()
                .host("127.0.0.1")
                .port(0)
                .handle((request, response) -> {
                    String requestId = request.requestHeaders().get(REQUEST_ID_HEADER);
                    String traceId = request.requestHeaders().get(TRACE_ID_HEADER);
                    LAST_RECEIVED_TRACE_ID.set(traceId);
                    LAST_RECEIVED_REQUEST_ID.set(requestId);

                    String body = """
                            {"data":{"status":"UP","service":"business-api"},"meta":{"traceId":"%s"}}
                            """.formatted(requestId);

                    return response.status(200)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .header(REQUEST_ID_HEADER, DOWNSTREAM_RESPONSE_HEADER)
                            .sendString(Mono.just(body))
                            .then();
                })
                .bindNow();

        registry.add("BUSINESS_API_URL", () -> "http://127.0.0.1:" + businessStub.port());
    }

    @AfterAll
    static void stopBusinessStub() {
        if (businessStub != null) {
            businessStub.disposeNow();
        }
    }

    @Value("${local.server.port}")
    private int port;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private RouteDefinitionLocator routeDefinitionLocator;

    private WebTestClient webTestClient;

    @BeforeEach
    void setUp() {
        webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + port)
                .build();
    }

    @Test
    void gatewayContextLoads() {
        assertThat(applicationContext).isNotNull();
    }

    @Test
    void environmentValidatorIsRegisteredInGatewayContext() {
        assertThat(applicationContext.getBean(ApplicationEnvironmentValidator.class))
                .isInstanceOf(ApplicationEnvironmentValidator.class);
    }

    @Test
    void livenessReturnsOk() {
        webTestClient.get()
                .uri("/actuator/health/liveness")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.details").doesNotExist();
    }

    @Test
    void readinessReturnsOkWithoutCheckingBusinessApi() {
        webTestClient.get()
                .uri("/actuator/health/readiness")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.status").isEqualTo("UP")
                .jsonPath("$.details").doesNotExist();
    }

    @Test
    void onlyBusinessApiRouteIsConfigured() {
        List<RouteDefinition> routes = routeDefinitionLocator.getRouteDefinitions().collectList().block();

        assertThat(routes).isNotNull().hasSize(1);
        RouteDefinition route = routes.getFirst();
        assertThat(route.getId()).isEqualTo("business-api");
        assertThat(route.getUri().toString()).startsWith("http://127.0.0.1:");
        assertThat(route.getPredicates())
                .anySatisfy(predicate -> {
                    assertThat(predicate.getName()).isEqualTo("Path");
                    assertThat(predicate.getArgs()).containsValue("/api/**");
                })
                .noneSatisfy(predicate -> assertThat(predicate.getArgs()).containsValue("/actuator/**"));
    }

    @Test
    void validRequestAndTraceIdsArePreservedAndForwarded() {
        String suppliedTraceId = "0123456789abcdef0123456789abcdef";
        String suppliedRequestId = "test-request-123";

        EntityExchangeResult<String> result = webTestClient.get()
                .uri("/api/v1/health")
                .header(REQUEST_ID_HEADER, suppliedRequestId)
                .header(TRACE_ID_HEADER, suppliedTraceId)
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(REQUEST_ID_HEADER, suppliedRequestId)
                .expectBody(String.class)
                .returnResult();

        String bodyRequestId = JsonPath.read(result.getResponseBody(), "$.meta.traceId");

        assertThat(bodyRequestId).isEqualTo(suppliedRequestId);
        assertThat(LAST_RECEIVED_REQUEST_ID.get()).isEqualTo(suppliedRequestId);
        assertThat(result.getResponseHeaders().getFirst(TRACE_ID_HEADER)).isEqualTo(suppliedTraceId);
        assertThat(LAST_RECEIVED_TRACE_ID.get()).isEqualTo(suppliedTraceId);
        assertThat(result.getResponseHeaders().getFirst(REQUEST_ID_HEADER))
                .isNotEqualTo(DOWNSTREAM_RESPONSE_HEADER);
    }

    @Test
    void missingRequestIdGeneratesUuidAndMatchesDownstream() {
        EntityExchangeResult<String> result = webTestClient.get()
                .uri("/api/v1/health")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult();

        String responseRequestId = result.getResponseHeaders().getFirst(REQUEST_ID_HEADER);
        String bodyRequestId = JsonPath.read(result.getResponseBody(), "$.meta.traceId");

        assertThat(responseRequestId)
                .matches(VALID_REQUEST_ID_PATTERN)
                .isEqualTo(bodyRequestId)
                .isEqualTo(LAST_RECEIVED_REQUEST_ID.get());
        assertThatCode(() -> UUID.fromString(responseRequestId)).doesNotThrowAnyException();
    }

    @Test
    void invalidRequestIdIsReplacedAndMatchesDownstream() {
        String invalidRequestId = "invalid request id";

        EntityExchangeResult<String> result = webTestClient.get()
                .uri("/api/v1/health")
                .header(REQUEST_ID_HEADER, invalidRequestId)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .returnResult();

        String responseRequestId = result.getResponseHeaders().getFirst(REQUEST_ID_HEADER);
        String bodyRequestId = JsonPath.read(result.getResponseBody(), "$.meta.traceId");

        assertThat(responseRequestId)
                .isNotEqualTo(invalidRequestId)
                .matches(VALID_REQUEST_ID_PATTERN)
                .isEqualTo(bodyRequestId)
                .isEqualTo(LAST_RECEIVED_REQUEST_ID.get());
        assertThatCode(() -> UUID.fromString(responseRequestId)).doesNotThrowAnyException();
    }
}
