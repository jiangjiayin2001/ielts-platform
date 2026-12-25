package com.ielts.platform.business.writing.domain;

/** Lifecycle of one asynchronous writing review task. */
public enum WritingReviewStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}
