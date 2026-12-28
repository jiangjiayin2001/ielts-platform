package com.ielts.platform.business.goals.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/**
 * Request body of {@code PUT /api/v1/goals}. PUT replaces the whole goal: any absent or null
 * field clears the stored value. Scores and {@code examDate} arrive in loose types so the service
 * can report precise field violations as 400 VALIDATION_ERROR instead of a generic parse error.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record UpdateGoalsRequest(
        BigDecimal targetOverall,
        BigDecimal targetListening,
        BigDecimal targetReading,
        BigDecimal targetWriting,
        BigDecimal targetSpeaking,
        String examDate,
        Integer dailyMinutes
) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
