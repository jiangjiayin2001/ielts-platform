package com.ielts.platform.business.practice.dto;

import java.util.List;

/**
 * Graded result of a whole-paper attempt. {@code scorePercent} uses {@code gradableCount} as its
 * denominator and is null when no question is auto-gradable; {@code estimatedBand} is only set for
 * LISTENING / READING (non-official reference conversion).
 */
public record PaperResultDataDto(
        String sessionId,
        String skill,
        String submittedAt,
        Integer elapsedSeconds,
        int totalQuestions,
        int gradableCount,
        int correctCount,
        Integer scorePercent,
        Double estimatedBand,
        List<PaperResultPartDto> parts
) {
}
