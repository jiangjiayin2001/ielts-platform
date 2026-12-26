package com.ielts.platform.business.writing.domain;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Default writing-review provider: AI service first, deterministic rules as the safety net (T85).
 *
 * <p>Acceptance of T85 is "a model outage must not block a submission, and the work must still be
 * finished after recovery". This decorator delivers the first half synchronously; the worker's
 * retry/backoff covers the second half, because a failed AI call is only recorded as a degraded
 * success here (never as a hard failure).
 *
 * <p>When {@code app.writing.ai.enabled} is false the AI provider bean does not exist and every
 * call goes straight to the rules, so the recorded {@code model_id} stays {@code rule-based-v1}.
 */
@Component
@Primary
public class DegradingWritingReviewer implements WritingReviewProvider {

    /** Engine id recorded when the AI call failed and the rules produced the report instead. */
    public static final String FALLBACK_MODEL_ID = RULE_BASED_MODEL_ID + "-fallback";

    private static final Logger LOGGER = LoggerFactory.getLogger(DegradingWritingReviewer.class);

    private final RuleBasedWritingReviewer ruleBased;
    private final ObjectProvider<AiServiceWritingReviewer> aiProvider;

    public DegradingWritingReviewer(
            RuleBasedWritingReviewer ruleBased,
            ObjectProvider<AiServiceWritingReviewer> aiProvider
    ) {
        this.ruleBased = ruleBased;
        this.aiProvider = aiProvider;
    }

    @Override
    public WritingReviewOutcome runReview(
            WritingTaskType taskType, String promptText, String essayText) {
        AiServiceWritingReviewer ai = aiProvider.getIfAvailable();
        if (ai == null) {
            return new WritingReviewOutcome(
                    ruleBased.review(taskType, promptText, essayText), ruleBased.modelId());
        }
        try {
            return ai.runReview(taskType, promptText, essayText);
        } catch (RuntimeException ex) {
            LOGGER.warn("writing_ai_review_failed_fallback_to_rules taskType={} reason={}",
                    taskType, ex.getMessage());
            return new WritingReviewOutcome(
                    ruleBased.review(taskType, promptText, essayText), FALLBACK_MODEL_ID);
        }
    }

    @Override
    public String modelId() {
        AiServiceWritingReviewer ai = aiProvider.getIfAvailable();
        return ai == null ? ruleBased.modelId() : ai.modelId();
    }

    @Override
    public com.ielts.platform.business.writing.dto.WritingReportDto review(
            WritingTaskType taskType, String promptText, String essayText) {
        return runReview(taskType, promptText, essayText).report();
    }
}
