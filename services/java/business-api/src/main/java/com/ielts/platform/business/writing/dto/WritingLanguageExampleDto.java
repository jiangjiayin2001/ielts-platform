package com.ielts.platform.business.writing.dto;

/** One original sentence paired with a readable rewriting suggestion. */
public record WritingLanguageExampleDto(
        String original,
        String suggestion,
        String reason
) {
}
