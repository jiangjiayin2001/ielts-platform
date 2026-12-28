package com.ielts.platform.business.practice.dto;

/** Request body of {@code POST /api/v1/papers/{paperId}/sessions}. */
public record StartPaperSessionRequest(String skill) {
}
