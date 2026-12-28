package com.ielts.platform.business.ops.repository;

import com.ielts.platform.business.ops.domain.OpsDomainCountsRow;
import com.ielts.platform.business.ops.domain.OpsStorageKindRow;
import com.ielts.platform.business.ops.domain.OpsTableSizeRow;

import java.util.List;
import java.util.Map;

/**
 * Read-only persistence boundary for the system/capacity snapshot (T98). Every method is a pure
 * SELECT; the service treats a thrown {@link RuntimeException} as "section degraded".
 */
public interface OpsSystemRepository {

    String selectDatabaseVersion();

    String selectSchemaVersion();

    /** Exact sum of data + index bytes of every table in the current schema. */
    long selectDatabaseBytes();

    List<OpsTableSizeRow> selectTableSizes(int limit);

    /** Row counts keyed by the {@code users.role} value (STUDENT/ADMIN/OPS). */
    Map<String, Long> selectUserCountsByRole();

    OpsDomainCountsRow selectDomainCounts();

    /** File count and byte total per {@code assets.kind}. */
    List<OpsStorageKindRow> selectStorageUsageByKind();
}
