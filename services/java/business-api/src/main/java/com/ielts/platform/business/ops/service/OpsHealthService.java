package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.ops.config.OpsMonitorProperties;
import com.ielts.platform.business.ops.dto.OpsHealthComponentDto;
import com.ielts.platform.business.ops.dto.OpsHealthCountersDto;
import com.ielts.platform.business.ops.dto.OpsHealthDto;
import com.ielts.platform.business.ops.repository.OpsMonitorRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Operations health snapshot (T51): database ping, schema version, event-writer freshness and
 * table counters. Pure read, OPS role only. Component probes are isolated with try/catch so a
 * failing probe downgrades its component instead of failing the whole endpoint, and details
 * never contain stack traces or connection strings.
 */
@Service
public class OpsHealthService {

    private static final String STATUS_UP = "UP";
    private static final String STATUS_DEGRADED = "DEGRADED";
    private static final String STATUS_DOWN = "DOWN";
    private static final long SLOW_DATABASE_NANOS = 50_000_000L;
    private static final long RECENT_WINDOW_HOURS = 24L;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final OpsMonitorRepository repository;
    private final OpsMonitorProperties properties;

    public OpsHealthService(OpsMonitorRepository repository, OpsMonitorProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @PreAuthorize("hasRole('OPS')")
    public OpsHealthDto getHealth() {
        CurrentUser.requireOps();
        Instant now = Instant.now();
        Instant since24Hours = now.minus(RECENT_WINDOW_HOURS, ChronoUnit.HOURS);

        OpsHealthComponentDto database = checkDatabase();
        OpsHealthComponentDto migrations = checkMigrations();
        long recentEvents = safeCountSince(since24Hours);
        OpsHealthComponentDto eventWriter = checkEventWriter(recentEvents);

        List<OpsHealthComponentDto> components = new ArrayList<>(3);
        components.add(database);
        components.add(migrations);
        components.add(eventWriter);

        String overall = deriveOverall(components);
        OpsHealthCountersDto counters = new OpsHealthCountersDto(
                safeCountAll(),
                recentEvents,
                safeOldestEventAt(),
                properties.getRetentionDays());
        return new OpsHealthDto(overall, UTC_SECONDS.format(now), components, counters);
    }

    private OpsHealthComponentDto checkDatabase() {
        long started = System.nanoTime();
        try {
            repository.pingDatabase();
            long elapsedNanos = Math.max(0L, System.nanoTime() - started);
            long elapsedMs = elapsedNanos / 1_000_000L;
            if (elapsedNanos < SLOW_DATABASE_NANOS) {
                return new OpsHealthComponentDto(
                        "database", STATUS_UP, "MySQL 连接正常，耗时 " + elapsedMs + "ms");
            }
            return new OpsHealthComponentDto(
                    "database", STATUS_DEGRADED, "MySQL 响应较慢，耗时 " + elapsedMs + "ms");
        } catch (RuntimeException ex) {
            return new OpsHealthComponentDto(
                    "database", STATUS_DOWN, ex.getClass().getSimpleName());
        }
    }

    private OpsHealthComponentDto checkMigrations() {
        try {
            String version = repository.selectLatestMigrationVersion();
            if (version == null || version.isBlank()) {
                return new OpsHealthComponentDto(
                        "migrations", STATUS_DEGRADED, "无法读取数据库结构版本");
            }
            String label = version.startsWith("V") ? version : "V" + version;
            return new OpsHealthComponentDto(
                    "migrations", STATUS_UP, "数据库结构版本 " + label);
        } catch (RuntimeException ex) {
            return new OpsHealthComponentDto(
                    "migrations", STATUS_DEGRADED, "无法读取数据库结构版本");
        }
    }

    private static OpsHealthComponentDto checkEventWriter(long recentEvents) {
        if (recentEvents > 0) {
            return new OpsHealthComponentDto(
                    "event-writer", STATUS_UP,
                    "近 24 小时收到 " + recentEvents + " 条后台消息");
        }
        return new OpsHealthComponentDto(
                "event-writer", STATUS_DEGRADED,
                "近 24 小时没有收到任何后台消息，请确认采集开关是否打开");
    }

    private long safeCountSince(Instant since) {
        try {
            return repository.countSince(since);
        } catch (RuntimeException ex) {
            return 0L;
        }
    }

    private long safeCountAll() {
        try {
            return repository.countAll();
        } catch (RuntimeException ex) {
            return 0L;
        }
    }

    private String safeOldestEventAt() {
        try {
            Instant oldest = repository.selectOldestCreatedAt();
            return oldest == null
                    ? null
                    : oldest.truncatedTo(ChronoUnit.MILLIS).toString();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static String deriveOverall(List<OpsHealthComponentDto> components) {
        boolean degraded = false;
        for (OpsHealthComponentDto component : components) {
            if (STATUS_DOWN.equals(component.status())) {
                return STATUS_DOWN;
            }
            if (STATUS_DEGRADED.equals(component.status())) {
                degraded = true;
            }
        }
        return degraded ? STATUS_DEGRADED : STATUS_UP;
    }
}
