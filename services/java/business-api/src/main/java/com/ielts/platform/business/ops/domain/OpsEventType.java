package com.ielts.platform.business.ops.domain;

/** Event vocabulary of an operations event; mirrors {@code ck_ops_events_type}. */
public enum OpsEventType {
    HTTP_REQUEST,
    HTTP_SLOW,
    HTTP_CLIENT_ERROR,
    HTTP_SERVER_ERROR
}
