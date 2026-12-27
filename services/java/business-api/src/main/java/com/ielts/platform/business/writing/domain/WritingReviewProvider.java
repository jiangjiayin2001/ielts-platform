package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingReportDto;

/**
 * Strategy boundary of the writing reviewer.
 *
 * <p>Implementations: the deterministic {@link RuleBasedWritingReviewer} (default), the optional
 * {@link AiServiceWritingReviewer} (calls the Python AI service) and
 * {@link DegradingWritingReviewer}, which tries the AI service first and falls back to the rules so
 * a model outage never blocks a submission.
 *
 * <p>The worker calls {@link #runReview}: it returns the report together with the id of the engine
 * that actually produced it, which the worker stores in {@code writing_reviews.model_id}. A plain
 * {@code review} implementation therefore stays truthful by construction; the degrading provider
 * overrides {@code runReview} itself because its engine depends on whether the fallback fired.
 */
public interface WritingReviewProvider {

    /** Engine id recorded when the deterministic rules produced the report. */
    String RULE_BASED_MODEL_ID = "rule-based-v1";

    WritingReportDto review(WritingTaskType taskType, String promptText, String essayText);

    /** Engine id of this provider; used for the report and for {@link #runReview}'s default. */
    default String modelId() {
        return RULE_BASED_MODEL_ID;
    }

    /** Report plus producing-engine id. */
    default WritingReviewOutcome runReview(
            WritingTaskType taskType, String promptText, String essayText) {
        return new WritingReviewOutcome(review(taskType, promptText, essayText), modelId());
    }
}
