package com.ielts.platform.business.admin.practice.dto;

/** Response of extracting one paper question into a standalone question set (T58). */
public record ExtractQuestionResultDto(
        String questionSetId,
        String title
) {
}
