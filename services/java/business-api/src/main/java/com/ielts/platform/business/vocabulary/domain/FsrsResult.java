package com.ielts.platform.business.vocabulary.domain;

/** Result of one FSRS scheduling step: the next memory state and the rounded interval in days. */
public record FsrsResult(FsrsState next, double intervalDays) {
}
