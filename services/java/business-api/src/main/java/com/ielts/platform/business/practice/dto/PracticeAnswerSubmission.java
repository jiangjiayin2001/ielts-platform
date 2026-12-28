package com.ielts.platform.business.practice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** One answer inside {@link SubmitPracticeRequest}. */
public record PracticeAnswerSubmission(
        @NotBlank @Size(max = 36) String questionId,
        @NotBlank @Size(max = 500) String answer
) {
}
