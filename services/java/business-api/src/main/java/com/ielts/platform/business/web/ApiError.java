package com.ielts.platform.business.web;

import java.util.List;

public record ApiError(String code, String message, List<FieldViolation> details, String traceId) {

    public record FieldViolation(String field, String reason) {
    }
}
