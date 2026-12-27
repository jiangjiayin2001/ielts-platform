package com.ielts.platform.business.practice.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

/** One paper row of {@code GET /api/v1/papers}; only skills that actually have parts are listed. */
public record PaperSummaryDto(
        String id,
        String title,
        String module,
        String description,
        @Size(max = 120) String sourceLabel,
        String licenseStatus,
        List<PaperSkillSummaryDto> skills
) {
}
