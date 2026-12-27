package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.service.AuthAuditLogger;
import com.ielts.platform.business.ops.config.OpsMonitorProperties;
import com.ielts.platform.business.ops.domain.OpsEventLevel;
import com.ielts.platform.business.ops.domain.OpsEventQuery;
import com.ielts.platform.business.ops.domain.OpsEventRow;
import com.ielts.platform.business.ops.domain.OpsEventType;
import com.ielts.platform.business.ops.domain.OpsException;
import com.ielts.platform.business.ops.domain.OpsLevelCountRow;
import com.ielts.platform.business.ops.dto.OpsEventCountsDto;
import com.ielts.platform.business.ops.dto.OpsEventDetailDto;
import com.ielts.platform.business.ops.dto.OpsEventDto;
import com.ielts.platform.business.ops.dto.OpsEventListDataDto;
import com.ielts.platform.business.ops.dto.OpsPageMetaDto;
import com.ielts.platform.business.ops.dto.OpsPurgedDto;
import com.ielts.platform.business.ops.repository.OpsMonitorRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Operations event query and purge side (T51): list events with filters, read one event with
 * its parsed detail, and purge events older than a cutoff. OPS role only, enforced by the
 * security chain and again via {@link CurrentUser#requireOps()}.
 */
@Service
public class OpsEventQueryService {

    public static final String ACTION_PURGE = "OPS_EVENT_PURGE";

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MIN_RETENTION_DAYS = 1;
    private static final int MAX_RETENTION_DAYS = 90;

    private final OpsMonitorRepository repository;
    private final ObjectMapper objectMapper;
    private final AuthAuditLogger authAuditLogger;
    private final OpsMonitorProperties properties;

    public OpsEventQueryService(
            OpsMonitorRepository repository,
            ObjectMapper objectMapper,
            AuthAuditLogger authAuditLogger,
            OpsMonitorProperties properties
    ) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.authAuditLogger = authAuditLogger;
        this.properties = properties;
    }

    @PreAuthorize("hasRole('OPS')")
    public OpsEventListDataDto listEvents(
            String rawLevel,
            String rawEventType,
            String rawKeyword,
            String rawFrom,
            String rawTo,
            String rawPage,
            String rawPageSize
    ) {
        CurrentUser.requireOps();
        Set<OpsEventLevel> levels = parseLevels(rawLevel);
        Set<OpsEventType> types = parseEventTypes(rawEventType);
        String pattern = parseKeyword(rawKeyword);
        Instant from = parseInstant(rawFrom, "from");
        Instant to = parseInstant(rawTo, "to");
        if (from != null && to != null && from.isAfter(to)) {
            throw OpsException.invalidFilter("'from' must not be after 'to'.");
        }
        int page = parsePage(rawPage);
        int pageSize = parsePageSize(rawPageSize);
        OpsEventQuery query = new OpsEventQuery(levels, types, pattern, from, to, page, pageSize);

        long total = repository.countEvents(query);
        long offset = query.offset();
        List<OpsEventRow> rows = total == 0 || offset >= total
                ? List.of()
                : repository.selectEvents(query, pageSize, offset);
        List<OpsEventDto> items = rows == null
                ? List.of()
                : rows.stream().map(OpsEventQueryService::toEventDto).toList();

        OpsEventCountsDto counts = countByLevel(query, total);
        OpsPageMetaDto pageMeta = new OpsPageMetaDto(
                page, pageSize, total, totalPages(total, pageSize));
        return new OpsEventListDataDto(items, pageMeta, counts);
    }

    @PreAuthorize("hasRole('OPS')")
    public OpsEventDetailDto getEvent(String eventId) {
        CurrentUser.requireOps();
        OpsEventRow row = repository.selectEventById(eventId)
                .orElseThrow(OpsException::eventNotFound);
        return new OpsEventDetailDto(
                row.id(),
                formatOccurredAt(row.createdAt()),
                row.level(),
                row.eventType(),
                row.source(),
                row.actorUserId(),
                row.actorRole(),
                row.httpMethod(),
                row.httpPath(),
                row.httpStatus(),
                row.durationMs(),
                row.traceId(),
                row.clientIp(),
                row.message(),
                parseDetail(row.detailJson()));
    }

    @PreAuthorize("hasRole('OPS')")
    @Transactional
    public OpsPurgedDto purgeEvents(String rawBeforeDays, String clientIp) {
        UUID actorUserId = CurrentUser.requireUserId();
        CurrentUser.requireOps();
        int beforeDays = parseBeforeDays(rawBeforeDays);
        Instant cutoff = Instant.now().truncatedTo(ChronoUnit.MILLIS)
                .minus(beforeDays, ChronoUnit.DAYS);
        int deleted = repository.deleteOlderThan(cutoff);
        String reason = "清理 " + beforeDays + " 天前的运维消息，共 " + deleted + " 条";
        authAuditLogger.record(
                ACTION_PURGE, actorUserId, "OPS", null, "SUCCESS", clientIp, reason);
        return new OpsPurgedDto(deleted, cutoff.toString());
    }

    // --- helpers ---

    private OpsEventCountsDto countByLevel(OpsEventQuery query, long total) {
        List<OpsLevelCountRow> rows = repository.countEventsByLevel(query);
        long info = 0;
        long warn = 0;
        long error = 0;
        if (rows != null) {
            for (OpsLevelCountRow row : rows) {
                if (row == null || row.level() == null) {
                    continue;
                }
                switch (row.level()) {
                    case "INFO" -> info = row.count();
                    case "WARN" -> warn = row.count();
                    case "ERROR" -> error = row.count();
                    default -> {
                        // Unknown values are ignored; the schema constraint keeps them out.
                    }
                }
            }
        }
        return new OpsEventCountsDto(info, warn, error, total);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseDetail(String detailJson) {
        if (detailJson == null || detailJson.isBlank()) {
            return null;
        }
        try {
            Object parsed = objectMapper.readValue(detailJson, Map.class);
            return parsed instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
        } catch (JacksonException ex) {
            return null;
        }
    }

    private static OpsEventDto toEventDto(OpsEventRow row) {
        return new OpsEventDto(
                row.id(),
                formatOccurredAt(row.createdAt()),
                row.level(),
                row.eventType(),
                row.source(),
                row.actorUserId(),
                row.actorRole(),
                row.httpMethod(),
                row.httpPath(),
                row.httpStatus(),
                row.durationMs(),
                row.traceId(),
                row.clientIp(),
                row.message());
    }

    private static String formatOccurredAt(LocalDateTime createdAt) {
        return createdAt == null ? null : createdAt.toInstant(ZoneOffset.UTC).toString();
    }

    private static Set<OpsEventLevel> parseLevels(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return Set.of();
        }
        Set<OpsEventLevel> levels = EnumSet.noneOf(OpsEventLevel.class);
        for (String token : value.split(",", -1)) {
            String trimmed = token.strip();
            if (trimmed.isEmpty()) {
                throw OpsException.invalidFilter("'level' contains an empty value.");
            }
            try {
                levels.add(OpsEventLevel.valueOf(trimmed));
            } catch (IllegalArgumentException ex) {
                throw OpsException.invalidFilter("Unknown 'level' value.");
            }
        }
        return levels;
    }

    private static Set<OpsEventType> parseEventTypes(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return Set.of();
        }
        Set<OpsEventType> types = EnumSet.noneOf(OpsEventType.class);
        for (String token : value.split(",", -1)) {
            String trimmed = token.strip();
            if (trimmed.isEmpty()) {
                throw OpsException.invalidFilter("'eventType' contains an empty value.");
            }
            try {
                types.add(OpsEventType.valueOf(trimmed));
            } catch (IllegalArgumentException ex) {
                throw OpsException.invalidFilter("Unknown 'eventType' value.");
            }
        }
        return types;
    }

    private static String parseKeyword(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (value.length() > MAX_KEYWORD_LENGTH) {
            throw OpsException.invalidFilter("'keyword' must be at most 100 characters.");
        }
        return LikePattern.containsPattern(value);
    }

    private static Instant parseInstant(String raw, String field) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ex) {
            try {
                return OffsetDateTime.parse(value).toInstant();
            } catch (DateTimeException second) {
                throw OpsException.invalidFilter(
                        "'" + field + "' must be an ISO-8601 UTC timestamp.");
            }
        }
    }

    private static int parsePage(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return DEFAULT_PAGE;
        }
        int page;
        try {
            page = Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw OpsException.invalidFilter("'page' must be an integer of at least 1.");
        }
        if (page < 1) {
            throw OpsException.invalidFilter("'page' must be an integer of at least 1.");
        }
        return page;
    }

    private static int parsePageSize(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return DEFAULT_PAGE_SIZE;
        }
        int pageSize;
        try {
            pageSize = Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            throw OpsException.invalidFilter("'pageSize' must be between 1 and 100.");
        }
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw OpsException.invalidFilter("'pageSize' must be between 1 and 100.");
        }
        return pageSize;
    }

    private int parseBeforeDays(String raw) {
        String value = trimToNull(raw);
        int days;
        if (value == null) {
            days = properties.getRetentionDays();
        } else {
            try {
                days = Integer.parseInt(value);
            } catch (NumberFormatException ex) {
                throw OpsException.invalidRetention("'beforeDays' must be between 1 and 90.");
            }
        }
        if (days < MIN_RETENTION_DAYS || days > MAX_RETENTION_DAYS) {
            throw OpsException.invalidRetention("'beforeDays' must be between 1 and 90.");
        }
        return days;
    }

    private static int totalPages(long totalElements, int pageSize) {
        return totalElements == 0 ? 0 : (int) ((totalElements + pageSize - 1) / pageSize);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
