package com.ielts.platform.business.health;

import com.jayway.jsonpath.JsonPath;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(HealthControllerTest.TestJdbcTemplateConfiguration.class)
class HealthControllerTest {

    private static final String REQUEST_ID_HEADER = "X-Request-Id";
    private static final String VALID_REQUEST_ID_PATTERN = "^[A-Za-z0-9._:-]{1,128}$";
    private static final String SELECT_ONE_SQL = "SELECT 1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private DataSourceProperties dataSourceProperties;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUpDatabaseHealth() {
        reset(jdbcTemplate);
        when(jdbcTemplate.queryForObject(SELECT_ONE_SQL, Integer.class)).thenReturn(1);
    }

    @Test
    void livenessReturnsOk() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void readinessReturnsOkWhenDatabaseIsAvailable() throws Exception {
        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.details").doesNotExist());
    }

    @Test
    void livenessRemainsUpWhenDatabaseIsUnavailable() throws Exception {
        when(jdbcTemplate.queryForObject(SELECT_ONE_SQL, Integer.class))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void readinessReturnsDownWhenDatabaseIsUnavailable() throws Exception {
        when(jdbcTemplate.queryForObject(SELECT_ONE_SQL, Integer.class))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"));
    }

    @Test
    void readinessRecoversWhenDatabaseBecomesAvailableAgain() throws Exception {
        when(jdbcTemplate.queryForObject(SELECT_ONE_SQL, Integer.class))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"))
                .thenReturn(1);

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void datasourceUsesManagedMySqlConfiguration() {
        assertThat(dataSource).isInstanceOf(HikariDataSource.class);
        assertThat(dataSourceProperties.getUrl())
                .isEqualTo("jdbc:mysql://mysql:3306/ielts_platform"
                        + "?sslMode=DISABLED"
                        + "&allowPublicKeyRetrieval=true"
                        + "&connectionTimeZone=UTC"
                        + "&forceConnectionTimeZoneToSession=true"
                        + "&characterEncoding=UTF-8");
        assertThat(dataSourceProperties.getUsername()).isEqualTo("ielts_app");
        assertThat(dataSourceProperties.getDriverClassName()).isEqualTo("com.mysql.cj.jdbc.Driver");
        assertThat(dataSourceProperties.getPassword()).isEqualTo("test-only-password");
        assertThat(transactionManager).isNotNull();
        assertThat(applicationContext.getBeanNamesForType(PlatformTransactionManager.class)).isNotEmpty();
    }

    @Test
    void businessHealthMatchesOpenApiContract() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().exists(REQUEST_ID_HEADER))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        String responseRequestId = result.getResponse().getHeader(REQUEST_ID_HEADER);

        Map<String, Object> root = JsonPath.read(body, "$");
        Map<String, Object> data = JsonPath.read(body, "$.data");
        Map<String, Object> meta = JsonPath.read(body, "$.meta");

        assertThat(root).containsOnlyKeys("data", "meta");
        assertThat(data).containsOnlyKeys("status", "service");
        assertThat(data.get("status")).isEqualTo("UP");
        assertThat(data.get("service")).isEqualTo("business-api");
        assertThat(meta).containsOnlyKeys("traceId");
        assertThat(meta.get("traceId")).isEqualTo(responseRequestId);
    }

    @Test
    void missingRequestIdGeneratesUuidAndMatchesResponseBody() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists(REQUEST_ID_HEADER))
                .andReturn();

        String responseRequestId = result.getResponse().getHeader(REQUEST_ID_HEADER);
        String bodyRequestId = JsonPath.read(result.getResponse().getContentAsString(), "$.meta.traceId");

        assertThat(responseRequestId)
                .matches(VALID_REQUEST_ID_PATTERN)
                .isEqualTo(bodyRequestId);
        assertThatCode(() -> UUID.fromString(responseRequestId)).doesNotThrowAnyException();
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void validRequestAndTraceIdsArePreserved() throws Exception {
        String suppliedRequestId = "test-request-123";
        String suppliedTraceId = "0123456789abcdef0123456789abcdef";

        MvcResult result = mockMvc.perform(get("/api/v1/health")
                        .header(REQUEST_ID_HEADER, suppliedRequestId)
                        .header("X-Trace-Id", suppliedTraceId))
                .andExpect(status().isOk())
                .andExpect(header().string(REQUEST_ID_HEADER, suppliedRequestId))
                .andExpect(header().string("X-Trace-Id", suppliedTraceId))
                .andReturn();

        String bodyRequestId = JsonPath.read(result.getResponse().getContentAsString(), "$.meta.traceId");

        assertThat(bodyRequestId).isEqualTo(suppliedRequestId);
        assertThat(MDC.get("request_id")).isNull();
        assertThat(MDC.get("trace_id")).isNull();
    }

    @Test
    void missingTraceIdIsGeneratedAs32HexCharacters() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Trace-Id"))
                .andReturn();

        assertThat(result.getResponse().getHeader("X-Trace-Id"))
                .matches("^[a-f0-9]{32}$");
    }

    @Test
    void invalidRequestIdIsReplacedWithUuid() throws Exception {
        String invalidRequestId = "invalid request id";
        MvcResult result = mockMvc.perform(get("/api/v1/health")
                        .header(REQUEST_ID_HEADER, invalidRequestId))
                .andExpect(status().isOk())
                .andExpect(header().exists(REQUEST_ID_HEADER))
                .andReturn();

        String responseRequestId = result.getResponse().getHeader(REQUEST_ID_HEADER);
        String bodyRequestId = JsonPath.read(result.getResponse().getContentAsString(), "$.meta.traceId");

        assertThat(responseRequestId)
                .isNotEqualTo(invalidRequestId)
                .matches(VALID_REQUEST_ID_PATTERN)
                .isEqualTo(bodyRequestId);
        assertThatCode(() -> UUID.fromString(responseRequestId)).doesNotThrowAnyException();
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void databaseBeansAreConfiguredWithoutUnapprovedInfrastructureBeans() {
        assertThat(applicationContext.getBeanNamesForType(DataSource.class)).isNotEmpty();
        assertThat(applicationContext.getBeanNamesForType(JdbcTemplate.class)).isNotEmpty();

        assertThat(applicationContext.getBeanNamesForType(RedisConnectionFactory.class)).isNotEmpty();
        assertThat(applicationContext.getBeanNamesForType(StringRedisTemplate.class)).isNotEmpty();

        String[] beanNames = applicationContext.getBeanDefinitionNames();

        assertThat(beanNames)
                .noneMatch(name -> {
                    String normalized = name.toLowerCase(Locale.ROOT);
                    return normalized.contains("rocketmq")
                            || normalized.contains("webclient")
                            || normalized.contains("aiprovider");
                });
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestJdbcTemplateConfiguration {

        @Bean
        @Primary
        JdbcTemplate testJdbcTemplate() {
            return mock(JdbcTemplate.class);
        }
    }
}