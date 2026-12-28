package com.ielts.platform.business.ops.dto;

/**
 * Redis section of {@code GET /api/v1/ops/system}. {@code status} is UP when INFO and DBSIZE
 * answered, DOWN otherwise (then {@code detail} carries the failure class and the counters stay
 * null). {@code hitRate} is {@code keyspace_hits / (keyspace_hits + keyspace_misses)} in
 * {@code [0, 1]} and null until the cache has recorded at least one lookup.
 */
public record OpsRedisDto(
        String status,
        String detail,
        String version,
        Long usedMemoryBytes,
        Long maxMemoryBytes,
        Long keys,
        Double hitRate,
        Integer connectedClients
) {
}
