package com.ielts.platform.business.ops.dto;

/**
 * One table of the capacity table list. {@code rows} is InnoDB's estimate from
 * {@code information_schema} (it can lag a little behind the exact count) while the byte sizes
 * are exact page totals.
 */
public record OpsTableSizeDto(
        String table,
        long rows,
        long dataBytes,
        long indexBytes
) {
}
