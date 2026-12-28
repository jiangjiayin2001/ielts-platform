package com.ielts.platform.business.practice.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * One answer inside the draft-save / submit body of a paper session. Single-value types send
 * {@code value}; multi-value types ({@code MULTIPLE_ANSWER}, {@code COMPLETION}) send {@code values}.
 */
public record PaperAnswerInput(
        @NotNull @Min(1) Integer questionNumber,
        @Size(max = 5000) String value,
        @Size(max = 20) List<@NotBlank @Size(max = 5000) String> values
) {
}
