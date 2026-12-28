package com.ielts.platform.business.practice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Body of {@code POST /api/v1/practice/sessions/{sessionId}/submit}. Every question of the set must
 * be answered exactly once; the service rejects partial submissions instead of silently scoring
 * missing questions as wrong.
 */
public record SubmitPracticeRequest(
        @NotEmpty @Size(max = 200) List<@Valid @NotNull PracticeAnswerSubmission> answers,
        @Min(0) @Max(86_400) Integer elapsedSeconds
) {
}
