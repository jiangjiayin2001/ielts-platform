package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.ops.domain.OpsErrorPathRow;
import com.ielts.platform.business.ops.domain.OpsEventLevel;
import com.ielts.platform.business.ops.domain.OpsEventQuery;
import com.ielts.platform.business.ops.domain.OpsEventType;
import com.ielts.platform.business.ops.domain.OpsException;
import com.ielts.platform.business.ops.domain.OpsHourlyRow;
import com.ielts.platform.business.ops.domain.OpsLevelCountRow;
import com.ielts.platform.business.ops.domain.OpsSlowPathRow;
import com.ielts.platform.business.ops.domain.OpsTotalsRow;
import com.ielts.platform.business.ops.domain.OpsTypeCountRow;
import com.ielts.platform.business.ops.dto.OpsErrorPathDto;
import com.ielts.platform.business.ops.dto.OpsLevelCountDto;
import com.ielts.platform.business.ops.dto.OpsMetricsDto;
import com.ielts.platform.business.ops.dto.OpsMetricsTotalsDto;
import com.ielts.platform.business.ops.dto.OpsSeriesPointDto;
import com.ielts.platform.business.ops.dto.OpsSlowPathDto;
import com.ielts.platform.business.ops.dto.OpsTypeCountDto;
import com.ielts.platform.business.ops.repository.OpsMonitorRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Operations metrics aggregation (T51). Pure read: no {@code @Transactional}. The window is
 * the last {@code windowHours} hourly buckets ending at the current UTC hour; empty buckets
 * and missing levels/event types are filled with zeros by this service.
 */
@Service
public class OpsMetricsService {

    private static final int DEFAULT_WINDOW_HOURS = 24;
    private static final int MIN_WINDOW_HOURS = 1;
    private static final int MAX_WINDOW_HOURS = 168;
    private static final int TOP_PATHS_LIMIT = 5;
    private static final int ERROR_RATE_SCALE = 4;

    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter HOURLY_BUCKET =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final OpsMonitorRepository repository;

    public OpsMetricsService(OpsMonitorRepository repository) {
        this.repository = repository;
    }

    @PreAuthorize("hasRole('OPS')")
    public OpsMetricsDto getMetrics(String rawWindowHours) {
        CurrentUser.requireOps();
        int windowHours = parseWindowHours(rawWindowHours);
        Instant now = Instant.now();
        Instant currentHour = now.truncatedTo(ChronoUnit.HOURS);
        Instant since = currentHour.minus(windowHours - 1L, ChronoUnit.HOURS);

        OpsTotalsRow totalsRow = repository.selectTotals(since);
        long requests = totalsRow == null ? 0 : totalsRow.requests();
        long errors = totalsRow == null ? 0 : totalsRow.errors();
        long slowRequests = totalsRow == null ? 0 : totalsRow.slowRequests();
        long avgDurationMs = totalsRow == null ? 0 : totalsRow.avgDurationMs();
        Integer p95 = repository.selectP95Duration(since);
        long p95DurationMs = p95 == null ? 0 : p95;

        OpsMetricsTotalsDto totals = new OpsMetricsTotalsDto(
                requests,
                errors,
                errorRate(errors, requests),
                slowRequests,
                avgDurationMs,
                p95DurationMs);

        OpsEventQuery windowQuery = new OpsEventQuery(
                Set.of(), Set.of(), null, since, null, 1, 1);
        List<OpsLevelCountDto> levels = buildLevels(repository.countEventsByLevel(windowQuery));
        List<OpsTypeCountDto> eventTypeCounts =
                buildEventTypeCounts(repository.countEventsByType(windowQuery));
        List<OpsSeriesPointDto> series = buildSeries(since, windowHours);
        List<OpsSlowPathDto> slowestPaths = buildSlowestPaths(
                repository.selectSlowestPaths(since, TOP_PATHS_LIMIT));
        List<OpsErrorPathDto> errorPaths = buildErrorPaths(
                repository.selectErrorPaths(since, TOP_PATHS_LIMIT));

        return new OpsMetricsDto(
                windowHours,
                UTC_SECONDS.format(now),
                totals,
                levels,
                series,
                slowestPaths,
                errorPaths,
                eventTypeCounts);
    }

    // --- helpers ---

    private static double errorRate(long errors, long requests) {
        if (requests <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(errors)
                .divide(BigDecimal.valueOf(requests), ERROR_RATE_SCALE, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static List<OpsLevelCountDto> buildLevels(List<OpsLevelCountRow> rows) {
        Map<OpsEventLevel, Long> counts = new EnumMap<>(OpsEventLevel.class);
        if (rows != null) {
            for (OpsLevelCountRow row : rows) {
                if (row == null || row.level() == null) {
                    continue;
                }
                try {
                    counts.put(OpsEventLevel.valueOf(row.level()), row.count());
                } catch (IllegalArgumentException ignored) {
                    // Unknown values cannot be written under the table CHECK constraint.
                }
            }
        }
        List<OpsLevelCountDto> levels = new ArrayList<>(OpsEventLevel.values().length);
        for (OpsEventLevel level : OpsEventLevel.values()) {
            levels.add(new OpsLevelCountDto(level.name(), counts.getOrDefault(level, 0L)));
        }
        return levels;
    }

    private static List<OpsTypeCountDto> buildEventTypeCounts(List<OpsTypeCountRow> rows) {
        Map<OpsEventType, Long> counts = new EnumMap<>(OpsEventType.class);
        if (rows != null) {
            for (OpsTypeCountRow row : rows) {
                if (row == null || row.eventType() == null) {
                    continue;
                }
                try {
                    counts.put(OpsEventType.valueOf(row.eventType()), row.count());
                } catch (IllegalArgumentException ignored) {
                    // Unknown values cannot be written under the table CHECK constraint.
                }
            }
        }
        List<OpsTypeCountDto> items = new ArrayList<>(OpsEventType.values().length);
        for (OpsEventType type : OpsEventType.values()) {
            items.add(new OpsTypeCountDto(type.name(), counts.getOrDefault(type, 0L)));
        }
        return items;
    }

    private List<OpsSeriesPointDto> buildSeries(Instant since, int windowHours) {
        Map<Instant, OpsHourlyRow> byBucket = new HashMap<>();
        List<OpsHourlyRow> rows = repository.selectHourlySeries(since);
        if (rows != null) {
            for (OpsHourlyRow row : rows) {
                if (row == null || row.bucketStart() == null) {
                    continue;
                }
                try {
                    Instant bucket = LocalDateTime.parse(row.bucketStart(), HOURLY_BUCKET)
                            .toInstant(ZoneOffset.UTC);
                    byBucket.put(bucket, row);
                } catch (DateTimeParseException ignored) {
                    // A malformed bucket label cannot come from the fixed SQL DATE_FORMAT.
                }
            }
        }
        List<OpsSeriesPointDto> series = new ArrayList<>(windowHours);
        for (int i = 0; i < windowHours; i++) {
            Instant bucket = since.plus(i, ChronoUnit.HOURS);
            OpsHourlyRow row = byBucket.get(bucket);
            series.add(new OpsSeriesPointDto(
                    UTC_SECONDS.format(bucket),
                    row == null ? 0 : row.requests(),
                    row == null ? 0 : row.errors(),
                    row == null ? 0 : row.avgDurationMs()));
        }
        return series;
    }

    private static List<OpsSlowPathDto> buildSlowestPaths(List<OpsSlowPathRow> rows) {
        if (rows == null) {
            return List.of();
        }
        return rows.stream()
                .map(row -> new OpsSlowPathDto(
                        row.method(),
                        row.path(),
                        row.count(),
                        row.avgDurationMs(),
                        row.maxDurationMs(),
                        row.errorCount()))
                .toList();
    }

    private static List<OpsErrorPathDto> buildErrorPaths(List<OpsErrorPathRow> rows) {
        if (rows == null) {
            return List.of();
        }
        return rows.stream()
                .map(row -> new OpsErrorPathDto(
                        row.method(),
                        row.path(),
                        row.count(),
                        row.lastStatus(),
                        row.lastMessage()))
                .toList();
    }

    private static int parseWindowHours(String raw) {
        String value = raw == null ? null : raw.strip();
        if (value == null || value.isEmpty()) {
            return DEFAULT_WINDOW_HOURS;
        }
        int windowHours;
        try {
            windowHours = Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw OpsException.invalidWindow("'windowHours' must be between 1 and 168.");
        }
        if (windowHours < MIN_WINDOW_HOURS || windowHours > MAX_WINDOW_HOURS) {
            throw OpsException.invalidWindow("'windowHours' must be between 1 and 168.");
        }
        return windowHours;
    }
}
