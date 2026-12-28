package com.ielts.platform.business.practice.dto;

/** {@code data} payload of {@code PUT /api/v1/paper-sessions/{sessionId}/answers}. */
public record SavePaperAnswersDataDto(int savedCount) {
}
