package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingReportDto;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

/**
 * Writing reviewer backed by the Python AI service ({@code POST /v1/writing/review}, T85).
 *
 * <p>Disabled by default: it is only registered by
 * {@link com.ielts.platform.business.writing.config.WritingProviderConfiguration} when
 * {@code app.writing.ai.enabled=true}. Any transport problem (connect refused, read timeout,
 * non-2xx, empty body) surfaces as {@link IllegalStateException} so the worker's retry/backoff and
 * {@link DegradingWritingReviewer} can handle it; this class never swallows errors.
 */
public class AiServiceWritingReviewer implements WritingReviewProvider {

    /** Engine id recorded when the AI service produced the report. */
    public static final String MODEL_ID = "ai-service-heuristic-v1";

    private static final String REVIEW_PATH = "/v1/writing/review";

    private final RestClient client;

    public AiServiceWritingReviewer(String baseUrl, Duration timeout, Duration connectTimeout) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeout);
        factory.setReadTimeout(timeout);
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public String modelId() {
        return MODEL_ID;
    }

    @Override
    public WritingReportDto review(WritingTaskType taskType, String promptText, String essayText) {
        WritingReportDto report;
        try {
            report = client.post()
                    .uri(REVIEW_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ReviewRequest(
                            taskType.name(),
                            promptText == null ? "" : promptText,
                            essayText))
                    .retrieve()
                    .body(WritingReportDto.class);
        } catch (RestClientException ex) {
            throw new IllegalStateException("ai-service writing review failed: " + ex.getMessage(), ex);
        }
        if (report == null) {
            throw new IllegalStateException("ai-service writing review returned an empty body");
        }
        if (report.criteria().isEmpty()) {
            throw new IllegalStateException("ai-service writing review returned no criteria");
        }
        return report;
    }

    /** Request body of {@code POST /v1/writing/review}; field names match the Python schema. */
    record ReviewRequest(String taskType, String promptText, String essayText) {
    }
}
