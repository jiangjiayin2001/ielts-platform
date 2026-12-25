package com.ielts.platform.business.writing.dto;

/** Body of {@code POST /api/v1/writing/reviews/{id}/revise}. */
public record ReviseWritingReviewRequest(String essayText) {
}
