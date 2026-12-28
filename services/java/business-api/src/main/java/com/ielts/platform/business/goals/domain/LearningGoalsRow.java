package com.ielts.platform.business.goals.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * One row of {@code learning_goals} (V17). Every target column is nullable: an unset or cleared
 * goal is stored as a row with nulls so {@code GET /api/v1/goals} can still return 200.
 */
public record LearningGoalsRow(
        UUID userId,
        BigDecimal targetOverall,
        BigDecimal targetListening,
        BigDecimal targetReading,
        BigDecimal targetWriting,
        BigDecimal targetSpeaking,
        LocalDate examDate,
        Integer dailyMinutes,
        Instant createdAt,
        Instant updatedAt
) {
}
