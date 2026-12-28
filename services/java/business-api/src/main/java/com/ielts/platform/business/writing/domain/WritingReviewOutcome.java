package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingReportDto;

/**
 * One review result plus the identifier of the engine that actually produced it, so the worker can
 * persist a truthful {@code writing_reviews.model_id} (a degraded run must not claim it came from
 * the AI service).
 */
public record WritingReviewOutcome(WritingReportDto report, String modelId) {

    public WritingReviewOutcome {
        if (report == null) {
            throw new IllegalArgumentException("report must not be null");
        }
        if (modelId == null || modelId.isBlank()) {
            throw new IllegalArgumentException("modelId must not be blank");
        }
    }
}
