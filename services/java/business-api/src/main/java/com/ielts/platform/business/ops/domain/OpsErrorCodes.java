package com.ielts.platform.business.ops.domain;

/** Stable error codes of the operations console read/purge endpoints (T51). */
public final class OpsErrorCodes {

    public static final String OPS_INVALID_FILTER = "OPS_INVALID_FILTER";
    public static final String OPS_INVALID_WINDOW = "OPS_INVALID_WINDOW";
    public static final String OPS_INVALID_RETENTION = "OPS_INVALID_RETENTION";
    public static final String OPS_EVENT_NOT_FOUND = "OPS_EVENT_NOT_FOUND";
    public static final String OPS_AUDIT_NOT_FOUND = "OPS_AUDIT_NOT_FOUND";

    public static final String MESSAGE_OPS_INVALID_FILTER = "The event filter is invalid.";
    public static final String MESSAGE_OPS_INVALID_WINDOW = "The windowHours parameter is invalid.";
    public static final String MESSAGE_OPS_INVALID_RETENTION = "The beforeDays parameter is invalid.";
    public static final String MESSAGE_OPS_EVENT_NOT_FOUND = "The operations event does not exist.";
    public static final String MESSAGE_OPS_AUDIT_NOT_FOUND = "The audit record does not exist.";

    private OpsErrorCodes() {
    }
}
