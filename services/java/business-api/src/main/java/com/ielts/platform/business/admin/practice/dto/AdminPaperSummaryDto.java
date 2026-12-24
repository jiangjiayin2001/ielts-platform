package com.ielts.platform.business.admin.practice.dto;

import com.ielts.platform.business.practice.dto.PaperSkillSummaryDto;
import jakarta.validation.constraints.Size;

import java.util.List;

/** One row of {@code GET /api/v1/admin/papers}. */
public record AdminPaperSummaryDto(
        String id,
        String title,
        String module,
        String licenseStatus,
        String description,
        @Size(max = 120) String sourceLabel,
        String createdAt,
        List<PaperSkillSummaryDto> skills,
        int questionCount
) {
}
