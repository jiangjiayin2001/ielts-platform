package com.ielts.platform.business.goals.dto;

import java.math.BigDecimal;

/**
 * Data payload of {@code GET /api/v1/goals}, {@code PUT /api/v1/goals} and the {@code goals}
 * block of {@code GET /api/v1/dashboard}. All fields are nullable when the learner has never set
 * a goal (or cleared every field): {@code updatedAt} is only present after the first save and
 * {@code daysUntilExam} is null when there is no {@code examDate}.
 */
public record LearningGoalsDto(
        BigDecimal targetOverall,
        BigDecimal targetListening,
        BigDecimal targetReading,
        BigDecimal targetWriting,
        BigDecimal targetSpeaking,
        String examDate,
        Integer dailyMinutes,
        Long daysUntilExam,
        String updatedAt
) {
}
