package com.ielts.platform.business.practice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request body of {@code POST /api/v1/paper-sessions/{sessionId}/submit}. The body may be absent
 * or empty: previously saved drafts (and automatically submitted attempts) are graded as they are.
 */
public record SubmitPaperRequest(
        @Size(max = 200) List<@Valid @NotNull PaperAnswerInput> answers
) {
}
