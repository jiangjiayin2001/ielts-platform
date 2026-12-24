package com.ielts.platform.business.admin.practice.domain;

/**
 * Error codes for administrator question-bank management, raised as
 * {@code com.ielts.platform.business.admin.domain.AdminException} and mapped by
 * {@code AdminExceptionHandler}. Field validation (400) reuses the shared
 * {@code AuthException.validation} + {@code VALIDATION_ERROR} code.
 */
public final class AdminPracticeErrorCodes {

    public static final String QUESTION_SET_NOT_FOUND = "ADMIN_PRACTICE_QUESTION_SET_NOT_FOUND";
    public static final String QUESTION_SEQ_CONFLICT = "ADMIN_PRACTICE_QUESTION_SEQ_CONFLICT";
    public static final String PAPER_NOT_FOUND = "ADMIN_PRACTICE_PAPER_NOT_FOUND";
    public static final String PAPER_PART_CONFLICT = "ADMIN_PRACTICE_PAPER_PART_CONFLICT";
    public static final String PAPER_HAS_SESSIONS = "ADMIN_PRACTICE_PAPER_HAS_SESSIONS";

    public static final String MESSAGE_QUESTION_SET_NOT_FOUND = "The question set does not exist.";
    public static final String MESSAGE_QUESTION_SEQ_CONFLICT =
            "The question set changed concurrently. Refresh and try again.";
    public static final String MESSAGE_PAPER_NOT_FOUND = "The exam paper does not exist.";
    public static final String MESSAGE_PAPER_PART_CONFLICT =
            "The part order or question numbering conflicts with the existing paper.";
    public static final String MESSAGE_PAPER_HAS_SESSIONS =
            "The exam paper already has practice sessions and cannot be deleted.";

    private AdminPracticeErrorCodes() {
    }
}
