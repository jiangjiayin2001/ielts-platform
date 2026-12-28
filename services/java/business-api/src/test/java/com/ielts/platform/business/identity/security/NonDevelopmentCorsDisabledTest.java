package com.ielts.platform.business.identity.security;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * HTTP-level negative test for the CORS boundary: outside {@code development}, no CORS configuration
 * source is registered, so browser preflight must not receive {@code Access-Control-Allow-Origin}.
 */
@SpringBootTest(properties = {
        "app.environment=production",
        // T100：非本地环境缺失可信代理配置会直接启动失败，这里按真实部署补齐。
        "app.security.trusted-proxies.cidrs=172.19.0.0/16",
        "app.security.jwt.secret=prod-only-hs256-secret-for-cors-negative-test-0123456789",
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
class NonDevelopmentCorsDisabledTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Environment environment;

    @Test
    void productionDoesNotRegisterCorsForPreflightOrSimpleRequest() throws Exception {
        assertThat(environment.getProperty("app.environment")).isEqualTo("production");

        MvcResult preflight = mockMvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andReturn();
        assertThat(preflight.getResponse().getHeaders(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEmpty();

        MvcResult simple = mockMvc.perform(get("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173"))
                .andReturn();
        assertThat(simple.getResponse().getHeaders(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN)).isEmpty();
    }
}
