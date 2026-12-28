package com.ielts.platform.business.ops.dto;

import java.util.List;

/**
 * Database section of {@code GET /api/v1/ops/system}: server version, applied schema version,
 * total table bytes, the local connection pool and the largest tables. {@code pool} is null when
 * the data source is not a Hikari pool.
 */
public record OpsDatabaseDto(
        String version,
        String schemaVersion,
        long totalBytes,
        OpsDatabasePoolDto pool,
        List<OpsTableSizeDto> tables
) {
}
