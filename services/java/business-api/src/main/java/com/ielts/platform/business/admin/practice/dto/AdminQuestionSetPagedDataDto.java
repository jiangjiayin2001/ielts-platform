package com.ielts.platform.business.admin.practice.dto;

import java.util.List;

/** Paged response of {@code GET /api/v1/admin/question-sets}: page starts at 1. */
public record AdminQuestionSetPagedDataDto(
        List<AdminQuestionSetItemDto> items,
        int page,
        int pageSize,
        long total
) {
    public AdminQuestionSetPagedDataDto {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
