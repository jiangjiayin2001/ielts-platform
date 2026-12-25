package com.ielts.platform.business.vocabulary.domain;

/** Four-level recall rating used by FSRS-5. */
public enum FsrsRating {
    AGAIN(1),
    HARD(2),
    GOOD(3),
    EASY(4);

    private final int value;

    FsrsRating(int value) {
        this.value = value;
    }

    public int value() {
        return value;
    }
}
