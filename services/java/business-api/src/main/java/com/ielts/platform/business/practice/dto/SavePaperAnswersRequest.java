package com.ielts.platform.business.practice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Request body of {@code PUT /api/v1/paper-sessions/{sessionId}/answers}. */
public record SavePaperAnswersRequest(
        @NotNull @Size(max = 200) List<@Valid @NotNull PaperAnswerInput> answers
) {
}
