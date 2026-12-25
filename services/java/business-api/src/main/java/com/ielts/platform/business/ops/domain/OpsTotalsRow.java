package com.ielts.platform.business.ops.domain;

/** Aggregate totals of the operations events inside one metrics window. */
public record OpsTotalsRow(
        long requests,
        long errors,
        long slowRequests,
        long avgDurationMs
) {
}
