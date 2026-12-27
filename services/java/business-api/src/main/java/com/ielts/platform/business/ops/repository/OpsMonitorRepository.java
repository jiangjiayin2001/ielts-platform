package com.ielts.platform.business.ops.repository;

import com.ielts.platform.business.ops.domain.OpsErrorPathRow;
import com.ielts.platform.business.ops.domain.OpsEventQuery;
import com.ielts.platform.business.ops.domain.OpsEventRow;
import com.ielts.platform.business.ops.domain.OpsHourlyRow;
import com.ielts.platform.business.ops.domain.OpsLevelCountRow;
import com.ielts.platform.business.ops.domain.OpsSlowPathRow;
import com.ielts.platform.business.ops.domain.OpsTotalsRow;
import com.ielts.platform.business.ops.domain.OpsTypeCountRow;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Read/purge persistence boundary for the operations console (T51). Kept separate from the
 * append-only {@code OpsEventRepository} so the write path stays minimal.
 */
public interface OpsMonitorRepository {

    long countEvents(OpsEventQuery query);

    List<OpsEventRow> selectEvents(OpsEventQuery query, int limit, long offset);

    Optional<OpsEventRow> selectEventById(String eventId);

    List<OpsLevelCountRow> countEventsByLevel(OpsEventQuery query);

    List<OpsTypeCountRow> countEventsByType(OpsEventQuery query);

    OpsTotalsRow selectTotals(Instant since);

    Integer selectP95Duration(Instant since);

    List<OpsHourlyRow> selectHourlySeries(Instant since);

    List<OpsSlowPathRow> selectSlowestPaths(Instant since, int limit);

    List<OpsErrorPathRow> selectErrorPaths(Instant since, int limit);

    long countAll();

    long countSince(Instant since);

    /** Earliest event timestamp in UTC, or {@code null} when the table is empty. */
    Instant selectOldestCreatedAt();

    int deleteOlderThan(Instant cutoff);

    String selectLatestMigrationVersion();

    Integer pingDatabase();
}
