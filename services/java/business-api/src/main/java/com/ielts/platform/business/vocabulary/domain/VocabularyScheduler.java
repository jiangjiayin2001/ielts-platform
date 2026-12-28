package com.ielts.platform.business.vocabulary.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Spaced-repetition scheduler (pure functions, no clock or persistence dependency).
 *
 * <p>Rules:
 * <ul>
 *   <li>{@code KNOWN}: stage increases by 1 up to 5; the next review uses the interval table
 *       entry of the new stage ([10 minutes, 1 day, 2 days, 4 days, 7 days, 15 days]).</li>
 *   <li>{@code UNSURE}: stage stays unchanged; review again in 10 minutes.</li>
 *   <li>{@code FORGOT}: stage resets to 0; review again in 10 minutes.</li>
 * </ul>
 */
public final class VocabularyScheduler {

    public static final int MIN_STAGE = 0;
    public static final int MAX_STAGE = 5;
    public static final int INITIAL_STAGE = 0;

    private static final Duration SHORT_INTERVAL = Duration.ofMinutes(10);
    private static final List<Duration> STAGE_INTERVALS = List.of(
            Duration.ofMinutes(10),
            Duration.ofDays(1),
            Duration.ofDays(2),
            Duration.ofDays(4),
            Duration.ofDays(7),
            Duration.ofDays(15));

    private VocabularyScheduler() {
    }

    /** Result of one schedule calculation: the new stage and the next review instant. */
    public record Schedule(int stage, Instant nextReviewAt) {
    }

    public static Schedule schedule(int currentStage, ReviewResult result, Instant now) {
        if (currentStage < MIN_STAGE || currentStage > MAX_STAGE) {
            throw new IllegalArgumentException("Stage must be between 0 and 5.");
        }
        if (result == null) {
            throw new IllegalArgumentException("Review result is required.");
        }
        if (now == null) {
            throw new IllegalArgumentException("Reference time is required.");
        }
        return switch (result) {
            case KNOWN -> {
                int nextStage = Math.min(currentStage + 1, MAX_STAGE);
                yield new Schedule(nextStage, now.plus(STAGE_INTERVALS.get(nextStage)));
            }
            case UNSURE -> new Schedule(currentStage, now.plus(SHORT_INTERVAL));
            case FORGOT -> new Schedule(MIN_STAGE, now.plus(SHORT_INTERVAL));
        };
    }
}
