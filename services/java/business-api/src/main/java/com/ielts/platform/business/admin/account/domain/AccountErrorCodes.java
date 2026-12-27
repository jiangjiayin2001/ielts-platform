package com.ielts.platform.business.admin.account.domain;

/**
 * Error codes for administrator account management (T53b), raised as
 * {@code com.ielts.platform.business.admin.domain.AdminException} and mapped by
 * {@code AdminExceptionHandler}. Field validation (400) reuses the shared
 * {@code AuthException.validation} + {@code VALIDATION_ERROR} code and duplicate emails reuse
 * {@code EMAIL_ALREADY_EXISTS} from the identity module.
 */
public final class AccountErrorCodes {

    public static final String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";
    public static final String ACCOUNT_NOT_MANAGEABLE = "ACCOUNT_NOT_MANAGEABLE";
    public static final String ACCOUNT_SELF_OPERATION = "ACCOUNT_SELF_OPERATION";
    public static final String ACCOUNT_ROLE_NOT_ALLOWED = "ACCOUNT_ROLE_NOT_ALLOWED";
    public static final String ACCOUNT_STATUS_NOT_ALLOWED = "ACCOUNT_STATUS_NOT_ALLOWED";
    public static final String LAST_ADMIN_PROTECTED = "LAST_ADMIN_PROTECTED";

    public static final String MESSAGE_ACCOUNT_NOT_FOUND = "The account does not exist.";
    public static final String MESSAGE_ACCOUNT_NOT_MANAGEABLE =
            "Operations accounts are not managed through this interface.";
    public static final String MESSAGE_ACCOUNT_SELF_STATUS =
            "不能修改自己的账号状态，请让另一位管理员操作";
    public static final String MESSAGE_ACCOUNT_SELF_OPERATION =
            "不能对自己的账号执行此操作，请让另一位管理员操作";
    public static final String MESSAGE_ACCOUNT_ROLE_NOT_ALLOWED = "Role must be STUDENT or ADMIN.";
    public static final String MESSAGE_ACCOUNT_STATUS_NOT_ALLOWED = "Status must be ACTIVE or DISABLED.";
    public static final String MESSAGE_LAST_ADMIN_PROTECTED =
            "至少保留一名启用中的管理员，不能停用或降级最后一位管理员";

    private AccountErrorCodes() {
    }
}
