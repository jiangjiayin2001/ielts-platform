package com.ielts.platform.business.admin.practice.dto;

/** Response of {@code POST .../parts/{partId}/questions/from-bank} (T58). */
public record AdminPaperPartQuestionsAddedDto(
        int added,
        AdminPaperPartDto part
) {
}
