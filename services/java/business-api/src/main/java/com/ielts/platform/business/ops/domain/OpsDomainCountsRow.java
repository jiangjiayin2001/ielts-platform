package com.ielts.platform.business.ops.domain;

/** Exact row counts of the business tables shown in the data-volume section. */
public record OpsDomainCountsRow(
        long questionSets,
        long questions,
        long papers,
        long vocabWords,
        long assets,
        long auditLogs,
        long opsEvents
) {
}
