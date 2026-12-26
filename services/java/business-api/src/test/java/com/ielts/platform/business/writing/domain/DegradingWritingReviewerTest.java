package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingCriterionDto;
import com.ielts.platform.business.writing.dto.WritingReportDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The safety net of T85: whatever happens to the AI service, a submission must still receive a
 * report, and the recorded engine id must describe what really produced it.
 */
class DegradingWritingReviewerTest {

    private final RuleBasedWritingReviewer rules = new RuleBasedWritingReviewer();

    @SuppressWarnings("unchecked")
    private static ObjectProvider<AiServiceWritingReviewer> provider(AiServiceWritingReviewer value) {
        ObjectProvider<AiServiceWritingReviewer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private static WritingReportDto aiReport() {
        return new WritingReportDto(
                new BigDecimal("6.5"),
                "ai-service heuristic",
                250,
                4,
                List.of(new WritingCriterionDto(
                        RuleBasedWritingReviewer.CRITERION_TASK_ACHIEVEMENT,
                        RuleBasedWritingReviewer.LABEL_TASK_ACHIEVEMENT,
                        new BigDecimal("6.5"), "ai")),
                List.of(),
                List.of(),
                List.of(),
                List.of());
    }

    @Test
    void usesRulesAndPlainModelIdWhenAiProviderIsNotConfigured() {
        DegradingWritingReviewer reviewer =
                new DegradingWritingReviewer(rules, provider(null));

        WritingReviewOutcome outcome = reviewer.runReview(WritingTaskType.TASK2, "Prompt", "word ".repeat(60));

        assertThat(outcome.modelId()).isEqualTo(WritingReviewProvider.RULE_BASED_MODEL_ID);
        assertThat(outcome.report().criteria()).isNotEmpty();
    }

    @Test
    void prefersAiServiceWhenItAnswersAndKeepsItsModelId() {
        AiServiceWritingReviewer ai = mock(AiServiceWritingReviewer.class);
        when(ai.runReview(any(), any(), any()))
                .thenReturn(new WritingReviewOutcome(aiReport(), AiServiceWritingReviewer.MODEL_ID));
        when(ai.modelId()).thenReturn(AiServiceWritingReviewer.MODEL_ID);
        DegradingWritingReviewer reviewer = new DegradingWritingReviewer(rules, provider(ai));

        WritingReviewOutcome outcome = reviewer.runReview(WritingTaskType.TASK2, "Prompt", "word ".repeat(60));

        assertThat(outcome.modelId()).isEqualTo(AiServiceWritingReviewer.MODEL_ID);
        assertThat(outcome.report().overallEstimate()).isEqualByComparingTo(new BigDecimal("6.5"));
    }

    @Test
    void fallsBackToRulesAndMarksModelIdAsFallbackWhenAiServiceFails() {
        AiServiceWritingReviewer ai = mock(AiServiceWritingReviewer.class);
        when(ai.runReview(any(), any(), any()))
                .thenThrow(new IllegalStateException("ai-service writing review failed: timeout"));
        DegradingWritingReviewer reviewer = new DegradingWritingReviewer(rules, provider(ai));

        WritingReviewOutcome outcome = reviewer.runReview(WritingTaskType.TASK2, "Prompt", "word ".repeat(60));

        assertThat(outcome.modelId())
                .isEqualTo(DegradingWritingReviewer.FALLBACK_MODEL_ID)
                .isEqualTo("rule-based-v1-fallback");
        assertThat(outcome.report().criteria()).isNotEmpty();
        assertThat(outcome.report().confidenceOrLimitations()).isNotBlank();
    }

    @Test
    void reviewStaysAvailableForCallersThatOnlyNeedTheReport() {
        DegradingWritingReviewer reviewer = new DegradingWritingReviewer(rules, provider(null));

        WritingReportDto report = reviewer.review(WritingTaskType.TASK1, "Prompt", "word ".repeat(30));

        assertThat(report.criteria()).hasSize(4);
    }
}
