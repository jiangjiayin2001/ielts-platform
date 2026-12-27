package com.ielts.platform.business.writing.dto;

import com.ielts.platform.business.writing.domain.WritingReviewStatus;

/** Lightweight submission response: {@code { reviewId, status }}. */
public record SubmitWritingReviewResponseDto(String reviewId, WritingReviewStatus status) {
}
