package com.ielts.platform.business.ops.service;

import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.identity.domain.AuditLogQuery;
import com.ielts.platform.business.identity.domain.AuditLogRow;
import com.ielts.platform.business.identity.repository.AuditLogQueryRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.ops.domain.OpsException;
import com.ielts.platform.business.ops.dto.OpsAuditCountsDto;
import com.ielts.platform.business.ops.dto.OpsAuditItemDto;
import com.ielts.platform.business.ops.dto.OpsAuditListDataDto;
import com.ielts.platform.business.ops.dto.OpsPageMetaDto;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Operations audit trail (T98): read-only, filtered, paged access to {@code audit_logs}.
 *
 * <p>Query parameters arrive as raw strings so every invalid value becomes an {@code OPS_*}
 * error code instead of a framework 400. Filters: {@code actorRole} (STUDENT/ADMIN/OPS),
 * {@code action} (prefix), {@code result} (SUCCESS/FAILURE), {@code keyword} (contains over
 * action, note, IP and trace id), and the {@code [from, to]} ISO-8601 UTC window. OPS role only,
 * enforced by the security chain and again through {@link CurrentUser#requireOps()}.
 */
@Service
public class OpsAuditQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MAX_ACTION_LENGTH = 64;
    private static final String[] RESULTS = {"SUCCESS", "FAILURE"};

    private final AuditLogQueryRepository repository;

    public OpsAuditQueryService(AuditLogQueryRepository repository) {
        this.repository = repository;
    }

    @PreAuthorize("hasRole('OPS')")
    public OpsAuditListDataDto listAudit(
            String rawActorRole,
            String rawAction,
            String rawResult,
            String rawKeyword,
            String rawFrom,
            String rawTo,
            String rawPage,
            String rawPageSize
    ) {
        CurrentUser.requireOps();
        String actorRole = parseActorRole(rawActorRole);
        String actionPattern = parseActionPattern(rawAction);
        String result = parseResult(rawResult);
        String keywordPattern = parseKeyword(rawKeyword);
        Instant from = parseInstant(rawFrom, "from");
        Instant to = parseInstant(rawTo, "to");
        if (from != null && to != null && from.isAfter(to)) {
            throw OpsException.invalidFilter("'from' must not be after 'to'.");
        }
        int page = parsePage(rawPage);
        int pageSize = parsePageSize(rawPageSize);
        AuditLogQuery query = new AuditLogQuery(
                actorRole, actionPattern, result, keywordPattern, from, to, page, pageSize);

        long total = repository.count(query);
        List<AuditLogRow> rows = total == 0 || query.offset() >= total
                ? List.of()
                : repository.select(query);
        List<OpsAuditItemDto> items = rows == null
                ? List.of()
                : rows.stream().map(OpsAuditQueryService::toItem).toList();
        Map<String, Long> resultCounts = repository.countByResult(query);
        long success = resultCounts == null ? 0L : resultCounts.getOrDefault("SUCCESS", 0L);
        long failure = resultCounts == null ? 0L : resultCounts.getOrDefault("FAILURE", 0L);

        OpsPageMetaDto pageMeta = new OpsPageMetaDto(
                page, pageSize, total, totalPages(total, pageSize));
        return new OpsAuditListDataDto(items, pageMeta, new OpsAuditCountsDto(success, failure, total));
    }

    @PreAuthorize("hasRole('OPS')")
    public OpsAuditItemDto getAudit(String auditId) {
        CurrentUser.requireOps();
        String id = trimToNull(auditId);
        if (id == null || id.length() > 36) {
            throw OpsException.auditNotFound();
        }
        return repository.selectById(id)
                .map(OpsAuditQueryService::toItem)
                .orElseThrow(OpsException::auditNotFound);
    }

    private static OpsAuditItemDto toItem(AuditLogRow row) {
        return new OpsAuditItemDto(
                row.id(),
                formatOccurredAt(row.createdAt()),
                row.actorUserId(),
                row.actorEmail(),
                row.actorRole(),
                row.action(),
                row.targetUserId(),
                row.targetEmail(),
                row.result(),
                row.ipAddress(),
                row.traceId(),
                row.note());
    }

    private static String formatOccurredAt(java.time.LocalDateTime createdAt) {
        return createdAt == null ? null : createdAt.toInstant(ZoneOffset.UTC).toString();
    }

    private static String parseActorRole(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        for (UserRole role : UserRole.values()) {
            if (role.name().equals(upper)) {
                return role.name();
            }
        }
        throw OpsException.invalidFilter("'" + value + "' is not a known actorRole.");
    }

    private static String parseActionPattern(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (value.length() > MAX_ACTION_LENGTH) {
            throw OpsException.invalidFilter("'action' must be at most 64 characters.");
        }
        return LikePattern.escapeLiteral(value) + "%";
    }

    private static String parseResult(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        for (String allowed : RESULTS) {
            if (allowed.equals(upper)) {
                return allowed;
            }
        }
        throw OpsException.invalidFilter("'result' must be SUCCESS or FAILURE.");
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
