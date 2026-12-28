package com.ielts.platform.business.ops.domain;

/** One row of the capacity table list: rows estimate and exact byte totals per table. */
public record OpsTableSizeRow(
        String table,
        long rows,
        long dataBytes,
        long indexBytes
) {
}
