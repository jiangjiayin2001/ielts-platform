package com.ielts.platform.business.ops.repository;

import com.ielts.platform.business.ops.domain.OpsErrorPathRow;
import com.ielts.platform.business.ops.domain.OpsEventQuery;
import com.ielts.platform.business.ops.domain.OpsEventRow;
import com.ielts.platform.business.ops.domain.OpsHourlyRow;
import com.ielts.platform.business.ops.domain.OpsLevelCountRow;
import com.ielts.platform.business.ops.domain.OpsSlowPathRow;
import com.ielts.platform.business.ops.domain.OpsTotalsRow;
import com.ielts.platform.business.ops.domain.OpsTypeCountRow;
import com.ielts.platform.business.ops.mapper.OpsEventMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Thin MyBatis implementation of {@link OpsMonitorRepository}; all SQL lives in
 * {@code mappers/ops/OpsEventMapper.xml}. Enum filters are sent as names so the IN clause
 * binds plain strings; empty filters become null (no predicate).
 */
@Repository
public class MyBatisOpsMonitorRepository implements OpsMonitorRepository {

    private final OpsEventMapper mapper;

    public MyBatisOpsMonitorRepository(OpsEventMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public long countEvents(OpsEventQuery query) {
        return mapper.countEvents(
                enumNames(query.levels()),
                enumNames(query.types()),
                query.keyword(),
                query.from(),
                query.to());
    }

    @Override
    public List<OpsEventRow> selectEvents(OpsEventQuery query, int limit, long offset) {
        return mapper.selectEvents(
                enumNames(query.levels()),
                enumNames(query.types()),
                query.keyword(),
                query.from(),
                query.to(),
                limit,
                offset);
    }

    @Override
    public Optional<OpsEventRow> selectEventById(String eventId) {
        return Optional.ofNullable(mapper.selectEventById(eventId));
    }

    @Override
    public List<OpsLevelCountRow> countEventsByLevel(OpsEventQuery query) {
        return mapper.countEventsByLevel(
                enumNames(query.levels()),
                enumNames(query.types()),
                query.keyword(),
                query.from(),
                query.to());
    }

    @Override
    public List<OpsTypeCountRow> countEventsByType(OpsEventQuery query) {
        return mapper.countEventsByType(
                enumNames(query.levels()),
                enumNames(query.types()),
                query.keyword(),
                query.from(),
                query.to());
    }

    @Override
    public OpsTotalsRow selectTotals(Instant since) {
        return mapper.selectTotals(since);
    }

    @Override
    public Integer selectP95Duration(Instant since) {
        return mapper.selectP95Duration(since);
    }

    @Override
    public List<OpsHourlyRow> selectHourlySeries(Instant since) {
        return mapper.selectHourlySeries(since);
    }

    @Override
    public List<OpsSlowPathRow> selectSlowestPaths(Instant since, int limit) {
        return mapper.selectSlowestPaths(since, limit);
    }

    @Override
    public List<OpsErrorPathRow> selectErrorPaths(Instant since, int limit) {
        return mapper.selectErrorPaths(since, limit);
    }

    @Override
    public long countAll() {
        return mapper.countAll();
    }

    @Override
    public long countSince(Instant since) {
        return mapper.countSince(since);
    }

    @Override
    public Instant selectOldestCreatedAt() {
        LocalDateTime oldest = mapper.selectOldestCreatedAt();
        return oldest == null ? null : oldest.toInstant(ZoneOffset.UTC);
    }

    @Override
    public int deleteOlderThan(Instant cutoff) {
        return mapper.deleteOlderThan(cutoff);
    }

    @Override
    public String selectLatestMigrationVersion() {
        return mapper.selectLatestMigrationVersion();
    }

    @Override
    public Integer pingDatabase() {
        return mapper.pingDatabase();
    }

    private static List<String> enumNames(Collection<? extends Enum<?>> values) {
        if (values == null || values.isEmpty()) {
            return null;
        }
        return values.stream().map(value -> value.name()).toList();
    }
}
