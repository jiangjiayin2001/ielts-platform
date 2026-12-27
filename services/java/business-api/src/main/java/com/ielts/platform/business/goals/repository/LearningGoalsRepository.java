package com.ielts.platform.business.goals.repository;

import com.ielts.platform.business.goals.domain.LearningGoalsRow;

import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port of the learner learning-goals slice. Every method takes the user id explicitly
 * so ownership can never be inferred from request input.
 */
public interface LearningGoalsRepository {

    /** Returns the learner's goal row, or empty when the learner never saved one. */
    Optional<LearningGoalsRow> findGoals(UUID userId);

    /** Inserts the row or overwrites every goal column for the existing user id. */
    void upsertGoals(LearningGoalsRow goals);

    /** Returns {@code user_profiles.timezone} for the learner, or null when no profile row exists. */
    String findUserTimezone(UUID userId);
}
