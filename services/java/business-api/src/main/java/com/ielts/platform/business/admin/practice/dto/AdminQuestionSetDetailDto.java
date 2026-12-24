package com.ielts.platform.business.admin.practice.dto;

import java.util.List;

/** Question set details plus its ordered questions (seq ascending). */
public record AdminQuestionSetDetailDto(
        String id,
        String title,
        String skill,
        String level,
        String audioUrl,
        int questionCount,
        String licenseStatus,
        String createdAt,
        List<AdminQuestionDto> questions
) {
}
