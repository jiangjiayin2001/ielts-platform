package com.ielts.platform.business.ops.mapper;

import com.ielts.platform.business.ops.domain.OpsErrorPathRow;
import com.ielts.platform.business.ops.domain.OpsEventInsertRow;
import com.ielts.platform.business.ops.domain.OpsEventRow;
import com.ielts.platform.business.ops.domain.OpsHourlyRow;
import com.ielts.platform.business.ops.domain.OpsLevelCountRow;
import com.ielts.platform.business.ops.domain.OpsSlowPathRow;
import com.ielts.platform.business.ops.domain.OpsTotalsRow;
import com.ielts.platform.business.ops.domain.OpsTypeCountRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Native MyBatis mapper for the append-only {@code ops_events} table (ADR 0007: no
 * MyBatis-Plus). All SQL lives in {@code classpath:mappers/ops/OpsEventMapper.xml}.
 */
@Mapper
public interface OpsEventMapper {

    void insert(@Param("event") OpsEventInsertRow event);

    long countEvents(
            @Param("levels") List<String> levels,
            @Param("types") List<String> types,
            @Param("pattern") String pattern,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    List<OpsEventRow> selectEvents(
            @Param("levels") List<String> levels,
            @Param("types") List<String> types,
            @Param("pattern") String pattern,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    OpsEventRow selectEventById(@Param("eventId") String eventId);

    List<OpsLevelCountRow> countEventsByLevel(
            @Param("levels") List<String> levels,
            @Param("types") List<String> types,
            @Param("pattern") String pattern,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    List<OpsTypeCountRow> countEventsByType(
            @Param("levels") List<String> levels,
            @Param("types") List<String> types,
            @Param("pattern") String pattern,
            @Param("from") Instant from,
            @Param("to") Instant to
    );

    OpsTotalsRow selectTotals(@Param("since") Instant since);

    Integer selectP95Duration(@Param("since") Instant since);

    List<OpsHourlyRow> selectHourlySeries(@Param("since") Instant since);

    List<OpsSlowPathRow> selectSlowestPaths(
            @Param("since") Instant since,
            @Param("limit") int limit
    );

    List<OpsErrorPathRow> selectErrorPaths(
            @Param("since") Instant since,
            @Param("limit") int limit
    );

    long countAll();

    long countSince(@Param("since") Instant since);

    LocalDateTime selectOldestCreatedAt();

    int deleteOlderThan(@Param("cutoff") Instant cutoff);

    String selectLatestMigrationVersion();

    Integer pingDatabase();
}
