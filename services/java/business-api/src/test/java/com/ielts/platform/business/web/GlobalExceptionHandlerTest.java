package com.ielts.platform.business.web;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(GlobalExceptionHandlerTest.ProbeConfiguration.class)
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void validationFailureReturnsFieldDetailsAndTraceId() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/probe/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "VALIDATION_ERROR");
        assertThat((String) json.read("$.error.details[0].field")).isEqualTo("email");
        String reason = json.read("$.error.details[0].reason");
        assertThat(reason).isNotBlank();
        assertThat(reason).doesNotContain("Exception", "java.", "at com.");
    }

    @Test
    void malformedJsonReturnsValidationError() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/probe/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertErrorEnvelope(result, "VALIDATION_ERROR");
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("Exception", "java.", "at com.");
    }

    @Test
    void unknownPathReturnsNotFoundWithTraceId() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/probe/does-not-exist"))
                .andExpect(status().isNotFound())
                .andReturn();

        assertErrorEnvelope(result, "NOT_FOUND");
    }

    @Test
    void unsupportedHttpMethodReturnsMethodNotAllowed() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/probe/validate"))
                .andExpect(status().isMethodNotAllowed())
                .andReturn();

        assertErrorEnvelope(result, "METHOD_NOT_ALLOWED");
    }

    @Test
    void unsupportedMediaTypeReturns415Not500() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/probe/echo")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("hi"))
                .andExpect(status().isUnsupportedMediaType())
                .andReturn();

        assertErrorEnvelope(result, "VALIDATION_ERROR");
        assertThat(result.getResponse().getStatus()).isNotEqualTo(500);
        assertThat(result.getResponse().getStatus()).isEqualTo(415);
    }

    @Test
    void missingRequiredRequestParameterReturns400Not500() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/probe/need-param"))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertErrorEnvelope(result, "VALIDATION_ERROR");
        assertThat(result.getResponse().getStatus()).isNotEqualTo(500);
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void requestParameterTypeMismatchReturns400Not500() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/probe/need-param")
                        .param("name", "abc")
                        .param("count", "notanumber"))
                .andExpect(status().isBadRequest())
                .andReturn();

        assertErrorEnvelope(result, "VALIDATION_ERROR");
        assertThat(result.getResponse().getStatus()).isNotEqualTo(500);
        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("Exception", "java.", "at com.", "NumberFormatException");
    }

    @Test
    void unexpectedExceptionReturnsSanitizedInternalError() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/probe/boom")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isInternalServerError())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "INTERNAL_ERROR");
        assertThat((String) json.read("$.error.message")).isEqualTo("An unexpected error occurred.");

        String body = result.getResponse().getContentAsString();
        assertThat(body)
                .doesNotContain("Exception")
                .doesNotContain("java.")
                .doesNotContain("at com.")
                .doesNotContain("Caused by")
                .doesNotContain("SELECT")
                .doesNotContain(ProbeController.class.getName())
                .doesNotContain(RuntimeException.class.getName());
    }

    @Test
    void successEnvelopeUsesMdcTraceId() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/probe/ok")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"learner@example.com\"}"))
                .andExpect(status().isOk())
                .andReturn();

        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        String traceId = json.read("$.meta.traceId");
        assertThat(traceId).isNotBlank();
        assertThat(traceId).isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
        assertThat((String) json.read("$.data.echo")).isEqualTo("learner@example.com");
    }

    @Test
    void constraintViolationOnRequestParameterReturnsValidationError() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/probe/constraint").param("q", ""))
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "VALIDATION_ERROR");
        String field = json.read("$.error.details[0].field");
        assertThat(field).isNotBlank();
        assertThat((String) json.read("$.error.details[0].reason"))
                .isNotBlank()
                .doesNotContain("Exception", "java.", "at com.");
    }

    @Test
    void healthResponseStructureRemainsUnchanged() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andReturn();

        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactlyInAnyOrder("data", "meta");
        assertThat((String) json.read("$.data.status")).isEqualTo("UP");
        assertThat((String) json.read("$.data.service")).isEqualTo("business-api");
        assertThat((String) json.read("$.meta.traceId"))
                .isNotBlank()
                .isEqualTo(result.getResponse().getHeader("X-Request-Id"));
    }

    private static DocumentContext assertErrorEnvelope(MvcResult result, String expectedCode) throws Exception {
        String body = result.getResponse().getContentAsString();
        DocumentContext json = JsonPath.parse(body);
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactly("error");
        assertThat((String) json.read("$.error.code")).isEqualTo(expectedCode);
        assertThat((String) json.read("$.error.message")).isNotBlank();

        String traceId = json.read("$.error.traceId");
        assertThat(traceId).isNotBlank();
        assertThat(traceId).isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
        return json;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProbeConfiguration {

        @Bean
        ProbeController probeController() {
            return new ProbeController();
        }
    }

    record ProbeRequest(@NotBlank String email) {
    }

    @RestController
    @RequestMapping("/api/v1/probe")
    static class ProbeController {

        @PostMapping("/validate")
        ApiResponse<Map<String, String>> validate(@Valid @RequestBody ProbeRequest request) {
            return ApiResponse.ok(Map.of("echo", request.email()));
        }

        @PostMapping("/ok")
        ApiResponse<Map<String, String>> ok(@Valid @RequestBody ProbeRequest request) {
            return ApiResponse.ok(Map.of("echo", request.email()));
        }

        @GetMapping("/constraint")
        ApiResponse<Map<String, String>> constraint(@RequestParam @NotBlank String q) {
            return ApiResponse.ok(Map.of("echo", q));
        }

        @PostMapping("/boom")
        ApiResponse<Map<String, Object>> boom(@RequestBody Map<String, Object> request) {
            throw new RuntimeException("Internal SQL failure: SELECT * FROM users at com.ielts.platform.business.web.ProbeController.boom");
        }

        @PostMapping(value = "/echo", consumes = MediaType.APPLICATION_JSON_VALUE)
        ApiResponse<Map<String, Object>> echo(@RequestBody Map<String, Object> request) {
            return ApiResponse.ok(Map.of("echo", request));
        }

        @GetMapping("/need-param")
        ApiResponse<Map<String, Object>> needParam(
                @RequestParam String name,
                @RequestParam(required = false, defaultValue = "1") int count
        ) {
            return ApiResponse.ok(Map.of("name", name, "count", count));
        }
    }
}
