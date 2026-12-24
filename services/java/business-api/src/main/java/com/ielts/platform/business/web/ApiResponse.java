package com.ielts.platform.business.web;

public record ApiResponse<T>(T data, Meta meta) {

    public record Meta(String traceId) {
    }

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(data, new Meta(TraceIdSupport.fromMdc()));
    }
}
