package com.ielts.platform.business.vocabulary.domain;

/**
 * FSRS-5 scheduler (pure functions, no clock or persistence dependency).
 *
 * <p>Implements the core FSRS-5 formulas with the default 19 weights:
 * <ul>
 *   <li>retrievability {@code R = (1 + FACTOR * elapsedDays / stability) ^ DECAY};</li>
 *   <li>difficulty update with a mean-regression term, clamped to {@code [1, 10]};</li>
 *   <li>stability growth on success and stability drop on {@code AGAIN};</li>
 *   <li>interval derived from stability and the target retention;</li>
 *   <li>state machine {@code NEW -> LEARNING -> REVIEW <-> RELEARNING}.</li>
 * </ul>
 */
public final class FsrsScheduler {

    /** FSRS-5 default parameters (19 weights), source: open-spaced-repetition FSRS-5 defaults. */
    private static final double[] W = {
            0.40255, 1.18385, 3.173, 15.69105, 7.1949,
            0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
            1.01925, 1.9395, 0.11, 0.29605, 2.2698,
            0.2315, 2.9898, 0.51655, 0.6621
    };

    private static final double DECAY = -0.5;
    private static final double FACTOR = 19.0 / 81.0;
    private static final double MIN_DIFFICULTY = 1.0;
    private static final double MAX_DIFFICULTY = 10.0;
    private static final double MIN_INTERVAL_DAYS = 1.0;
    private static final double MAX_INTERVAL_DAYS = 36500.0;

    private FsrsScheduler() {
    }

    /** FSRS-5 first stability for a rating: AGAIN -> W0, HARD -> W1, GOOD -> W2, EASY -> W3. */
    public static double initialStability(FsrsRating rating) {
        if (rating == null) {
            throw new IllegalArgumentException("Rating is required.");
        }
        return W[rating.value() - 1];
    }

    /**
     * Computes the next FSRS state and interval.
     *
     * @param state           current memory state (never null)
     * @param rating          recall rating (never null)
     * @param elapsedDays     days since the last review, negative values are treated as 0
     * @param targetRetention desired retention in {@code (0, 1)}
     */
    public static FsrsResult schedule(
            FsrsState state,
            FsrsRating rating,
            double elapsedDays,
            double targetRetention
    ) {
        if (state == null) {
            throw new IllegalArgumentException("State is required.");
        }
        if (rating == null) {
            throw new IllegalArgumentException("Rating is required.");
        }
        if (targetRetention <= 0.0 || targetRetention >= 1.0) {
            throw new IllegalArgumentException("Target retention must be between 0 and 1.");
        }
        double elapsed = Math.max(0.0, elapsedDays);
        String currentState = state.state() == null || state.state().isBlank()
                ? FsrsState.NEW
                : state.state();
        double stability = Math.max(0.0, state.stability());
        double difficulty = state.difficulty() <= 0.0
                ? 5.0
                : clamp(state.difficulty(), MIN_DIFFICULTY, MAX_DIFFICULTY);
        int reps = state.reps() + 1;
        int lapses = state.lapses();

        boolean firstReview = FsrsState.NEW.equals(currentState) || stability <= 0.0;
        double retrievability = stability <= 0.0 ? 0.0 : retrievability(elapsed, stability);

        int ratingValue = rating.value();
        double difficultyDelta = difficulty - W[4] * (ratingValue - 3);
        double regressed = W[5] + (difficultyDelta - W[5]) * Math.exp(-W[6] * (ratingValue - 3));
        double nextDifficulty = clamp(regressed, MIN_DIFFICULTY, MAX_DIFFICULTY);

        double nextStability;
        if (firstReview) {
            nextStability = W[ratingValue - 1];
        } else if (rating == FsrsRating.AGAIN) {
            nextStability = W[11]
                    * Math.pow(nextDifficulty, -W[12])
                    * (Math.pow(stability + 1.0, W[13]) - 1.0)
                    * Math.exp((1.0 - retrievability) * W[14]);
            lapses++;
        } else {
            double hardPenalty = rating == FsrsRating.HARD ? W[15] : 1.0;
            double easyBonus = rating == FsrsRating.EASY ? W[16] : 1.0;
            double growth = Math.exp(W[8])
                    * (11.0 - nextDifficulty)
                    * Math.pow(stability, -W[9])
                    * (Math.exp((1.0 - retrievability) * W[10]) - 1.0)
                    * hardPenalty
                    * easyBonus;
            nextStability = stability * (1.0 + growth);
        }
        if (!Double.isFinite(nextStability) || nextStability <= 0.0) {
            nextStability = Math.max(0.01, W[ratingValue - 1]);
        }

        String nextState = nextState(currentState, rating);
        double intervalDays;
        if (rating == FsrsRating.AGAIN) {
            intervalDays = 0.0;
        } else {
            double raw = nextStability / FACTOR
                    * (Math.pow(targetRetention, 1.0 / DECAY) - 1.0);
            double rounded = Math.round(raw);
            intervalDays = clamp(rounded, MIN_INTERVAL_DAYS, MAX_INTERVAL_DAYS);
        }
        return new FsrsResult(
                new FsrsState(nextState, nextStability, nextDifficulty, reps, lapses),
                intervalDays);
    }

    private static double retrievability(double elapsedDays, double stability) {
        if (stability <= 0.0) {
            return 0.0;
        }
        return Math.pow(1.0 + FACTOR * elapsedDays / stability, DECAY);
    }

    private static String nextState(String currentState, FsrsRating rating) {
        if (FsrsState.NEW.equals(currentState)) {
            return FsrsState.LEARNING;
        }
        if (rating == FsrsRating.AGAIN) {
            if (FsrsState.REVIEW.equals(currentState) || FsrsState.RELEARNING.equals(currentState)) {
                return FsrsState.RELEARNING;
            }
            return FsrsState.LEARNING;
        }
        return FsrsState.REVIEW;
    }

    private static double clamp(double value, double min, double max) {
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }
}
