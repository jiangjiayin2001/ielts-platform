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
    public static final String QUESTION_NOT_FOUND = "ADMIN_PRACTICE_QUESTION_NOT_FOUND";
    public static final String QUESTION_LAST_ONE = "ADMIN_PRACTICE_QUESTION_LAST_ONE";
    public static final String QUESTION_IN_USE = "ADMIN_PRACTICE_QUESTION_IN_USE";
    public static final String PAPER_NOT_FOUND = "ADMIN_PRACTICE_PAPER_NOT_FOUND";
    public static final String PAPER_PART_CONFLICT = "ADMIN_PRACTICE_PAPER_PART_CONFLICT";
    public static final String PAPER_HAS_SESSIONS = "ADMIN_PRACTICE_PAPER_HAS_SESSIONS";
    public static final String QUESTION_SET_IN_PAPER = "ADMIN_PRACTICE_QUESTION_SET_IN_PAPER";
    /** T58 new codes (kept in the existing ADMIN_PRACTICE_* error-code family). */
    public static final String PAPER_QUESTION_NUMBER_DUPLICATED = "PAPER_QUESTION_NUMBER_DUPLICATED";
    public static final String PAPER_IMPORT_INVALID = "PAPER_IMPORT_INVALID";
    public static final String QUESTION_SHAPE_INVALID = "QUESTION_SHAPE_INVALID";
    public static final String PAPER_PART_NOT_FOUND = "PAPER_PART_NOT_FOUND";

    public static final String MESSAGE_QUESTION_SET_NOT_FOUND = "The question set does not exist.";
    public static final String MESSAGE_QUESTION_SEQ_CONFLICT =
            "The question set changed concurrently. Refresh and try again.";
    public static final String MESSAGE_QUESTION_NOT_FOUND =
            "The question does not exist in this question set.";
    public static final String MESSAGE_QUESTION_LAST_ONE =
            "题组至少要保留一道题，如需清空请直接删除题组";
    public static final String MESSAGE_QUESTION_IN_USE =
            "这道题已经有学员作答记录，删掉会让历史成绩失真；建议直接修改题目内容，或把整个题组下架。";
    public static final String MESSAGE_PAPER_NOT_FOUND = "The exam paper does not exist.";
    public static final String MESSAGE_PAPER_PART_CONFLICT =
            "The part order or question numbering conflicts with the existing paper.";
    public static final String MESSAGE_PAPER_HAS_SESSIONS =
            "The exam paper already has practice sessions and cannot be deleted.";
    public static final String MESSAGE_QUESTION_SET_IN_PAPER =
            "这是试卷里的一个部分，请到试卷里删除";
    public static final String MESSAGE_PAPER_QUESTION_NUMBER_DUPLICATED = "题号与已有题目重复，请更换题号";
    public static final String MESSAGE_PAPER_IMPORT_INVALID = "试卷包内容有误，请修正后再导入";
    public static final String MESSAGE_PAPER_PART_NOT_FOUND = "试卷里的这个部分不存在，可能已被删除";

    private AdminPracticeErrorCodes() {
    }
}
