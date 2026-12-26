package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingReportDto;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Contract test of the Java side of {@code POST /v1/writing/review} (T85). A real HTTP stub is used
 * so the JSON field names exchanged with the Python service are actually exercised.
 */
class AiServiceWritingReviewerTest {

    private HttpServer server;
    private final AtomicReference<String> lastRequestBody = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String responseBody = "{}";
    private volatile long delayMillis = 0L;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/writing/review", exchange -> {
            lastRequestBody.set(new String(
                    exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            if (delayMillis > 0L) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private AiServiceWritingReviewer reviewer(Duration readTimeout) {
        return new AiServiceWritingReviewer(baseUrl(), readTimeout, Duration.ofSeconds(1));
    }

    @Test
    void mapsAiServicePayloadToReportAndSendsCamelCaseRequest() {
        responseBody = """
                {
                  "overallEstimate": 6.0,
                  "confidenceOrLimitations": "非官方分数，仅供训练参考",
                  "wordCount": 268,
                  "paragraphCount": 4,
                  "criteria": [
                    {"criterion": "TASK_ACHIEVEMENT", "label": "任务完成度",
                     "estimate": 6.0, "comment": "覆盖主要论点"}
                  ],
                  "strengths": ["结构清晰"],
                  "issues": [
                    {"criterion": "GRAMMATICAL_RANGE_ACCURACY", "message": "主谓一致",
                     "evidence": "people thinks"}
                  ],
                  "actionableSuggestions": ["统一第三人称单数"],
                  "languageExamples": [
                    {"original": "people thinks", "suggestion": "people think",
                     "reason": "主谓一致"}
                  ]
                }
                """;

        WritingReportDto report = reviewer(Duration.ofSeconds(3))
                .review(WritingTaskType.TASK2, "Some prompt", "word ".repeat(60));

        assertThat(report.overallEstimate()).isEqualByComparingTo(new BigDecimal("6.0"));
        assertThat(report.wordCount()).isEqualTo(268);
        assertThat(report.paragraphCount()).isEqualTo(4);
        assertThat(report.criteria()).hasSize(1);
        assertThat(report.criteria().getFirst().criterion()).isEqualTo("TASK_ACHIEVEMENT");
        assertThat(report.issues()).hasSize(1);
        assertThat(report.languageExamples()).hasSize(1);
        assertThat(lastRequestBody.get())
                .contains("\"taskType\":\"TASK2\"")
                .contains("\"promptText\":\"Some prompt\"")
                .contains("\"essayText\":\"word word");
    }

    @Test
    void nonSuccessStatusIsSurfacedAsFailureSoWorkerCanRetryOrDegrade() {
        status = 500;
        responseBody = "{\"error\":\"boom\"}";

        assertThatThrownBy(() -> reviewer(Duration.ofSeconds(3))
                .review(WritingTaskType.TASK2, "Prompt", "word ".repeat(60)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ai-service writing review failed");
    }

    @Test
    void payloadWithoutCriteriaIsRejectedInsteadOfPersisted() {
        responseBody = """
                {"overallEstimate": 6.0, "confidenceOrLimitations": "x", "wordCount": 10,
                 "paragraphCount": 1, "criteria": [], "strengths": [], "issues": [],
                 "actionableSuggestions": [], "languageExamples": []}
                """;

        assertThatThrownBy(() -> reviewer(Duration.ofSeconds(3))
                .review(WritingTaskType.TASK2, "Prompt", "word ".repeat(60)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no criteria");
    }

    @Test
    void timeoutIsSurfacedAsFailureInsteadOfHangingTheWorker() {
        delayMillis = 1_500L;
        responseBody = "{\"criteria\":[{\"criterion\":\"X\",\"label\":\"x\",\"estimate\":5.0,"
                + "\"comment\":\"c\"}]}";

        assertThatThrownBy(() -> reviewer(Duration.ofMillis(300))
                .review(WritingTaskType.TASK2, "Prompt", "word ".repeat(60)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void modelIdIsTheAiServiceEngineId() {
        assertThat(reviewer(Duration.ofSeconds(1)).modelId())
                .isEqualTo(AiServiceWritingReviewer.MODEL_ID)
                .isEqualTo("ai-service-heuristic-v1");
    }
}
