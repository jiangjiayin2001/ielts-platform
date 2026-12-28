package com.ielts.platform.business.admin.practice.dto;

import com.ielts.platform.business.practice.dto.PaperSkillSummaryDto;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Paper metadata plus its skills and parts (answers included for administrator checking). */
public record AdminPaperDetailDto(
        String id,
        String title,
        String module,
        String licenseStatus,
        String description,
        @Size(max = 120) String sourceLabel,
        String createdAt,
        int questionCount,
        List<PaperSkillSummaryDto> skills,
        List<AdminPaperPartDto> parts
) {
}
