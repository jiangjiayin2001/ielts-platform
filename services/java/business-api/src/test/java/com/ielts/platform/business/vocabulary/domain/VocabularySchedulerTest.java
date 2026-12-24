package com.ielts.platform.business.vocabulary.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SRS rules of T33: interval table on KNOWN, short re-queue on UNSURE/FORGOT and stage cap at 5.
 */
class VocabularySchedulerTest {

    private static final Instant NOW = Instant.parse("2026-12-24T08:00:00Z");

    @Test
    @DisplayName("KNOWN advances stage by 1 and uses the interval of the new stage")
    void knownAdvancesStageAndUsesNewStageInterval() {
        assertKnown(0, 1, Duration.ofDays(1));
        assertKnown(1, 2, Duration.ofDays(2));
        assertKnown(2, 3, Duration.ofDays(4));
        assertKnown(3, 4, Duration.ofDays(7));
        assertKnown(4, 5, Duration.ofDays(15));
    }

    @Test
    @DisplayName("KNOWN at stage 5 keeps stage 5 and schedules 15 days later (cap)")
    void knownAtMaximumStageStaysCapped() {
        assertKnown(5, 5, Duration.ofDays(15));
    }

    @Test
    @DisplayName("UNSURE keeps the current stage and schedules 10 minutes later")
    void unsureKeepsStageAndShortInterval() {
        VocabularyScheduler.Schedule schedule = VocabularyScheduler.schedule(3, ReviewResult.UNSURE, NOW);

        assertThat(schedule.stage()).isEqualTo(3);
        assertThat(schedule.nextReviewAt()).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    @Test
    @DisplayName("FORGOT resets the stage to 0 and schedules 10 minutes later")
    void forgotResetsStageAndShortInterval() {
        VocabularyScheduler.Schedule schedule = VocabularyScheduler.schedule(4, ReviewResult.FORGOT, NOW);

        assertThat(schedule.stage()).isEqualTo(VocabularyScheduler.MIN_STAGE);
        assertThat(schedule.nextReviewAt()).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    @Test
    @DisplayName("invalid stage, result or reference time are rejected")
    void rejectsInvalidArguments() {
        assertThatThrownBy(() -> VocabularyScheduler.schedule(-1, ReviewResult.KNOWN, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VocabularyScheduler.schedule(6, ReviewResult.KNOWN, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VocabularyScheduler.schedule(0, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> VocabularyScheduler.schedule(0, ReviewResult.KNOWN, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static void assertKnown(int currentStage, int expectedStage, Duration expectedInterval) {
        VocabularyScheduler.Schedule schedule =
                VocabularyScheduler.schedule(currentStage, ReviewResult.KNOWN, NOW);

        assertThat(schedule.stage()).isEqualTo(expectedStage);
        assertThat(schedule.nextReviewAt()).isEqualTo(NOW.plus(expectedInterval));
    }
}
