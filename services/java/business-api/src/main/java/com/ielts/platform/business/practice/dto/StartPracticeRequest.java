package com.ielts.platform.business.practice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/v1/practice/sessions}. The learner is always the authenticated caller. */
public record StartPracticeRequest(
        @NotBlank @Size(max = 36) String questionSetId
) {
}
