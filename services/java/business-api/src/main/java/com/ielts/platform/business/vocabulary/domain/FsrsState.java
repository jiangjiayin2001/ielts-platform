package com.ielts.platform.business.vocabulary.domain;

/** Immutable FSRS memory state of one word for one learner. */
public record FsrsState(
        String state,
        double stability,
        double difficulty,
        int reps,
        int lapses
) {
    public static final String NEW = "NEW";
    public static final String LEARNING = "LEARNING";
    public static final String REVIEW = "REVIEW";
    public static final String RELEARNING = "RELEARNING";

    public static FsrsState initial() {
        return new FsrsState(NEW, 0.0, 5.0, 0, 0);
    }
}
