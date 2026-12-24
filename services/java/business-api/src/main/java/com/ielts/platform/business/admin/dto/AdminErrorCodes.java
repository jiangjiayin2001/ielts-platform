package com.ielts.platform.business.admin.dto;

/** Frozen admin-management error codes (contracts/openapi/platform.yaml, ErrorCode). */
public final class AdminErrorCodes {

    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String FORBIDDEN = "FORBIDDEN";
    public static final String STUDENT_NOT_FOUND = "STUDENT_NOT_FOUND";
    public static final String EXPORT_TOO_LARGE = "EXPORT_TOO_LARGE";
    public static final String STUDENT_STATUS_CONFLICT = "STUDENT_STATUS_CONFLICT";

    public static final String MESSAGE_STUDENT_NOT_FOUND = "The student does not exist.";
    public static final String MESSAGE_EXPORT_TOO_LARGE = "The export exceeds the maximum number of rows.";
    public static final String MESSAGE_STUDENT_STATUS_CONFLICT =
            "The student status has changed. Refresh and try again.";
    public static final String MESSAGE_FORBIDDEN = "You do not have permission to perform this action.";

    private AdminErrorCodes() {
    }
}
