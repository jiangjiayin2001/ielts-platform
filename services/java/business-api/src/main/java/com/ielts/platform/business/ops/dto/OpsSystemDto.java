package com.ielts.platform.business.ops.dto;

import java.util.List;

/**
 * Data payload of {@code GET /api/v1/ops/system} (T98): runtime, storage, database, cache,
 * dependency and data-volume snapshot. Every probe is isolated, so a failing probe degrades its
 * own section instead of failing the whole snapshot.
 */
public record OpsSystemDto(
        String generatedAt,
        OpsRuntimeDto runtime,
        OpsStorageDto storage,
        OpsDatabaseDto database,
        OpsRedisDto redis,
        List<OpsDependencyDto> dependencies,
        OpsDataCountsDto counts
) {
}
