package com.ielts.platform.business.practice.domain;

/**
 * Stable error codes for the practice API. Mirrored verbatim in
 * {@code contracts/openapi/platform.yaml} and in the web client's {@code errorCodes.ts}.
 */
public final class PracticeErrorCodes {

    public static final String QUESTION_SET_NOT_FOUND = "PRACTICE_QUESTION_SET_NOT_FOUND";
    public static final String PAPER_NOT_FOUND = "PRACTICE_PAPER_NOT_FOUND";
    public static final String SESSION_NOT_FOUND = "PRACTICE_SESSION_NOT_FOUND";
    public static final String SESSION_ALREADY_SUBMITTED = "PRACTICE_SESSION_ALREADY_SUBMITTED";
    public static final String SESSION_NOT_SUBMITTED = "PRACTICE_SESSION_NOT_SUBMITTED";
    public static final String DATA_CORRUPT = "PRACTICE_DATA_CORRUPT";

    public static final String MESSAGE_QUESTION_SET_NOT_FOUND = "The question set does not exist.";
    public static final String MESSAGE_PAPER_NOT_FOUND = "The exam paper does not exist.";
    public static final String MESSAGE_SESSION_NOT_FOUND = "The practice session does not exist.";
    public static final String MESSAGE_SESSION_ALREADY_SUBMITTED = "The practice session has already been submitted.";
    public static final String MESSAGE_SESSION_NOT_SUBMITTED = "The practice session has not been submitted yet.";
    public static final String MESSAGE_DATA_CORRUPT = "The question content is not readable.";

    private PracticeErrorCodes() {
    }
}
