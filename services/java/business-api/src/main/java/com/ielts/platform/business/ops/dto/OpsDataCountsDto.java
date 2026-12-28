package com.ielts.platform.business.ops.dto;

/**
 * Row counts of the production tables, used as the "data volume" section of
 * {@code GET /api/v1/ops/system}. {@code users} is the sum of the three role buckets.
 */
public record OpsDataCountsDto(
        long students,
        long admins,
        long ops,
        long users,
        long questionSets,
        long questions,
        long papers,
        long vocabWords,
        long assets,
        long auditLogs,
        long opsEvents
) {
}
