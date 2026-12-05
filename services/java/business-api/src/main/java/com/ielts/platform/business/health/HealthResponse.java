package com.ielts.platform.business.health;

public record HealthResponse(HealthData data, ApiMeta meta) {

    public static HealthResponse up(String traceId) {
        return new HealthResponse(
                new HealthData("UP", "business-api"),
                new ApiMeta(traceId)
        );
    }

    public record HealthData(String status, String service) {
    }

    public record ApiMeta(String traceId) {
    }
}