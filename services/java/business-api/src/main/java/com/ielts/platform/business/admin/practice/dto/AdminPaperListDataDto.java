package com.ielts.platform.business.admin.practice.dto;

import com.ielts.platform.business.admin.dto.PageMetaDto;

import java.util.List;

/** {@code data} payload of {@code GET /api/v1/admin/papers}. */
public record AdminPaperListDataDto(
        List<AdminPaperSummaryDto> items,
        PageMetaDto page
) {
}
