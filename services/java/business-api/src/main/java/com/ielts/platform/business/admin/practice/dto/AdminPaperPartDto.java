package com.ielts.platform.business.admin.practice.dto;

import java.util.List;

/** One part / passage / task of a paper with its questions and type distribution. */
public record AdminPaperPartDto(
        String id,
        String skill,
        Integer partOrder,
        String partLabel,
        String title,
        String level,
        String instructions,
        String passageText,
        String audioUrl,
        Integer durationSeconds,
        int questionCount,
        List<AdminPaperTypeCountDto> typeDistribution,
        List<AdminPaperQuestionDto> questions
) {
}
