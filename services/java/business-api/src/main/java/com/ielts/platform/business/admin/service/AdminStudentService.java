package com.ielts.platform.business.admin.service;

import com.ielts.platform.business.admin.config.AdminProperties;
import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import com.ielts.platform.business.admin.domain.MaskedEmail;
import com.ielts.platform.business.admin.domain.StudentQuery;
import com.ielts.platform.business.admin.domain.StudentSort;
import com.ielts.platform.business.admin.domain.StudentStatus;
import com.ielts.platform.business.admin.dto.AdminErrorCodes;
import com.ielts.platform.business.admin.dto.PageMetaDto;
import com.ielts.platform.business.admin.dto.StudentDataDto;
import com.ielts.platform.business.admin.dto.StudentDetailDto;
import com.ielts.platform.business.admin.dto.StudentListDataDto;
import com.ielts.platform.business.admin.dto.StudentStatusUpdateRequest;
import com.ielts.platform.business.admin.dto.StudentSummaryDto;
import com.ielts.platform.business.admin.repository.AdminStudentRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AuthAuditLogger;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.dto.PracticeHistoryDataDto;
import com.ielts.platform.business.practice.dto.PracticeHistoryItemDto;
import com.ielts.platform.business.practice.repository.PracticeRepository;
import com.ielts.platform.business.practice.service.PracticeService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Administrator student management (D17): list, detail, status change and CSV export.
 *
 * <p>Security invariants: authorization is enforced both by the HTTP rules and here via
 * {@code @PreAuthorize} + {@link CurrentUser#requireAdmin()}; responses only ever expose masked
 * emails; every call writes an audit entry (success and failure) without raw emails, passwords,
 * tokens or full request bodies; page/export limits come from {@link AdminProperties}.
 */
@Service
public class AdminStudentService {

    public static final String ACTION_LIST = "ADMIN_STUDENTS_LIST";
    public static final String ACTION_VIEW = "ADMIN_STUDENT_VIEW";
    public static final String ACTION_PRACTICE_HISTORY = "ADMIN_STUDENT_PRACTICE_HISTORY";
    public static final String ACTION_STATUS = "ADMIN_STUDENT_STATUS";
    public static final String ACTION_EXPORT = "ADMIN_STUDENT_EXPORT";

    private static final int MAX_QUERY_LENGTH = 100;
    private static final int MAX_REASON_LENGTH = 200;
    private static final int STUDENT_HISTORY_LIMIT = 20;
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter FILENAME_TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    private final AdminStudentRepository studentRepository;
    private final PracticeRepository practiceRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuthAuditLogger auditLogger;
    private final AdminProperties properties;
    private final StudentExportWriter exportWriter;

    public AdminStudentService(
            AdminStudentRepository studentRepository,
            PracticeRepository practiceRepository,
            RefreshTokenRepository refreshTokenRepository,
            AuthAuditLogger auditLogger,
            AdminProperties properties,
            StudentExportWriter exportWriter
    ) {
        this.studentRepository = studentRepository;
        this.practiceRepository = practiceRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditLogger = auditLogger;
        this.properties = properties;
        this.exportWriter = exportWriter;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public StudentListDataDto listStudents(
            Integer pageParam,
            Integer sizeParam,
            String queryParam,
            String statusParam,
            String sortParam,
            String clientIp
    ) {
        AdminCaller caller = currentCaller();
        return audited(ACTION_LIST, null, caller, clientIp, null, target -> {
            int page = resolvePage(pageParam);
            int size = resolveSize(sizeParam);
            StudentQuery query = buildQuery(queryParam, statusParam);
            StudentSort sort = resolveSort(sortParam);

            long totalElements = studentRepository.countStudents(query);
            long offset = (long) page * size;
            List<AdminStudentRecord> records = totalElements == 0 || offset >= totalElements
                    ? List.of()
                    : studentRepository.findStudents(query, sort, size, offset);
            List<StudentSummaryDto> items = records.stream().map(AdminStudentService::toSummary).toList();
            return new StudentListDataDto(
                    items,
                    new PageMetaDto(page, size, totalElements, totalPages(totalElements, size)));
        });
    }

    @PreAuthorize("hasRole('ADMIN')")
    public StudentDataDto getStudent(String rawStudentId, String clientIp) {
        AdminCaller caller = currentCaller();
        return audited(ACTION_VIEW, rawStudentId, caller, clientIp, null, target -> {
            UUID studentId = requireStudentId(rawStudentId, target);
            AdminStudentRecord record = studentRepository.findStudentById(studentId, Instant.now())
                    .orElseThrow(AdminException::studentNotFound);
            return new StudentDataDto(toDetail(record));
        });
    }

    /**
     * Recent submitted practice attempts of one student (newest first, bounded to 20).
     *
     * <p>Reuses the learner history query and DTO mapping so score denominators and the
     * pending-review semantics stay identical on both sides.
     */
    @PreAuthorize("hasRole('ADMIN')")
    public PracticeHistoryDataDto getStudentPracticeHistory(String rawStudentId, String clientIp) {
        AdminCaller caller = currentCaller();
        return audited(ACTION_PRACTICE_HISTORY, rawStudentId, caller, clientIp, null, target -> {
            UUID studentId = requireStudentId(rawStudentId, target);
            studentRepository.findStudentById(studentId, Instant.now())
                    .orElseThrow(AdminException::studentNotFound);
            List<PracticeHistoryRow> rows = practiceRepository.findSubmittedHistory(
                    studentId, PracticeSessionStatus.SUBMITTED.toDatabase(), STUDENT_HISTORY_LIMIT);
            List<PracticeHistoryItemDto> items = rows.stream()
                    .map(PracticeService::toHistoryItem)
                    .toList();
            return new PracticeHistoryDataDto(items);
        });
    }

    /**
     * Changes a student's status with optimistic concurrency control (T13 / D19 / ADR 0004).
     *
     * <p>The transition itself is a single conditional UPDATE; there is never a read-then-write
     * of the status. Affected rows {@code 1} is the only case that writes an
     * {@code ADMIN_STUDENT_STATUS} success audit (and revokes refresh families when the target
     * is SUSPENDED). Affected rows {@code 0} is disambiguated inside the same transaction:
     * <ul>
     *   <li>unknown or non-STUDENT id → 404 {@code STUDENT_NOT_FOUND};</li>
     *   <li>{@code expectedStatus} omitted and the student already has the target status →
     *       idempotent 200 returning the current snapshot with no audit row at all;</li>
     *   <li>anything else (including any stale {@code expectedStatus}, even when the student
     *       already has the requested target status) → 409 {@code STUDENT_STATUS_CONFLICT}.</li>
     * </ul>
     *
     * <p>The generic {@link #audited} wrapper is deliberately not used here: an idempotent
     * repeat must not append a second status-change audit row. Failures still write one
     * {@code RESULT_FAILURE} audit row; a 409 conflict never persists the suspension reason.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public StudentDataDto updateStatus(
            String rawStudentId,
            StudentStatusUpdateRequest request,
            String clientIp
    ) {
        AdminCaller caller = currentCaller();
        String reasonForAudit = request != null && request.status() == StudentStatus.SUSPENDED
                ? trimToNull(request.reason())
                : null;
        UUID targetUserId = parseUuid(rawStudentId);
        try {
            UUID studentId = requireStudentId(rawStudentId, targetUserId);
            if (request == null || request.status() == null) {
                throw AuthException.validation("status", "Must be ACTIVE or SUSPENDED.");
            }
            StudentStatus targetStatus = request.status();
            StudentStatus expectedStatus = request.expectedStatus();
            if (expectedStatus == targetStatus) {
                // Equivalent to status is a meaningless request; rejected before any UPDATE.
                throw AuthException.validation("expectedStatus", "Must differ from status.");
            }
            if (targetStatus == StudentStatus.SUSPENDED) {
                String reason = trimToNull(request.reason());
                if (reason == null) {
                    throw AuthException.validation("reason", "Must not be blank when status is SUSPENDED.");
                }
                if (reason.length() > MAX_REASON_LENGTH) {
                    throw AuthException.validation("reason", "Must be at most 200 characters.");
                }
            }
            if (caller.userId().equals(studentId)) {
                throw AuthException.of(HttpStatus.FORBIDDEN, AdminErrorCodes.FORBIDDEN, AdminErrorCodes.MESSAGE_FORBIDDEN);
            }

            Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            int affectedRows = studentRepository.updateStatus(studentId, targetStatus, expectedStatus, now);
            if (affectedRows == 0) {
                AdminStudentRecord current = studentRepository.findStudentById(studentId, now)
                        .orElseThrow(AdminException::studentNotFound);
                if (expectedStatus == null && current.status() == targetStatus) {
                    // Idempotent success (D19 / ADR 0004): the student already has the target
                    // status and no guard was supplied. No transition happened, so no audit row
                    // (neither success nor failure) and no refresh-family revocation.
                    return new StudentDataDto(toDetail(current));
                }
                // Stale expectedStatus (even when the student is already in the target status)
                // or an inconsistent row: nothing was changed, report the conflict.
                throw AdminException.studentStatusConflict();
            }

            if (targetStatus == StudentStatus.SUSPENDED) {
                // Same transaction as the status change: revoke every live refresh family immediately.
                refreshTokenRepository.revokeAllForUser(studentId, now);
            }
            AdminStudentRecord updated = studentRepository.findStudentById(studentId, now)
                    .orElseThrow(AdminException::studentNotFound);
            auditLogger.record(ACTION_STATUS, caller.userId(), caller.role(), targetUserId,
                    AuditEntry.RESULT_SUCCESS, clientIp, reasonForAudit);
            return new StudentDataDto(toDetail(updated));
        } catch (RuntimeException ex) {
            // D19: a 409 conflict must not persist the suspension reason on the failure audit row.
            boolean conflict = ex instanceof AdminException adminEx
                    && AdminErrorCodes.STUDENT_STATUS_CONFLICT.equals(adminEx.code());
            auditLogger.record(ACTION_STATUS, caller.userId(), caller.role(), targetUserId,
                    AuditEntry.RESULT_FAILURE, clientIp, conflict ? null : reasonForAudit);
            throw ex;
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    public ExportFile exportStudents(String queryParam, String statusParam, String clientIp) {
        AdminCaller caller = currentCaller();
        return audited(ACTION_EXPORT, null, caller, clientIp, null, target -> {
            StudentQuery query = buildQuery(queryParam, statusParam);
            int maxRows = properties.getExport().getMaxRows();

            long totalElements = studentRepository.countStudents(query);
            if (totalElements > maxRows) {
                throw AdminException.exportTooLarge();
            }
            // Fetch one extra row so a concurrent insert can never cause a silent truncation.
            List<AdminStudentRecord> records =
                    studentRepository.findStudents(query, StudentSort.defaultSort(), maxRows + 1, 0L);
            if (records.size() > maxRows) {
                throw AdminException.exportTooLarge();
            }
            List<StudentSummaryDto> items = records.stream().map(AdminStudentService::toSummary).toList();
            byte[] content = exportWriter.write(items);
            String filename = "students-" + FILENAME_TIMESTAMP.format(Instant.now()) + ".csv";
            return new ExportFile(content, filename);
        });
    }

    private int resolvePage(Integer pageParam) {
        int page = pageParam == null ? 0 : pageParam;
        if (page < 0) {
            throw AuthException.validation("page", "Must be 0 or greater.");
        }
        return page;
    }

    private int resolveSize(Integer sizeParam) {
        int requested = sizeParam == null ? properties.getPageSize().getDefault() : sizeParam;
        if (requested < 1) {
            throw AuthException.validation("size", "Must be at least 1.");
        }
        // Values above the configured cap clamp down instead of failing (D17).
        return Math.min(requested, properties.getPageSize().getMax());
    }

    private StudentQuery buildQuery(String queryParam, String statusParam) {
        String query = trimToNull(queryParam);
        if (query != null && query.length() > MAX_QUERY_LENGTH) {
            throw AuthException.validation("query", "Must be at most 100 characters.");
        }
        StudentStatus status = null;
        String statusValue = trimToNull(statusParam);
        if (statusValue != null) {
            try {
                status = StudentStatus.valueOf(statusValue);
            } catch (IllegalArgumentException ex) {
                throw AuthException.validation("status", "Must be ACTIVE or SUSPENDED.");
            }
        }
        return new StudentQuery(query, status);
    }

    private StudentSort resolveSort(String sortParam) {
        try {
            return StudentSort.parse(sortParam);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation(
                    "sort",
                    "Must be one of createdAt, lastLoginAt, displayName (optionally prefixed with '-').");
        }
    }

    private static UUID requireStudentId(String rawStudentId, UUID parsedTarget) {
        if (parsedTarget == null) {
            throw AuthException.validation("studentId", "Must be a valid UUID.");
        }
        return parsedTarget;
    }

    private AdminCaller currentCaller() {
        UUID userId = CurrentUser.requireUserId();
        UserRole role = CurrentUser.requireAdmin();
        return new AdminCaller(userId, role.name());
    }

    private <T> T audited(
            String action,
            String rawTargetId,
            AdminCaller caller,
            String clientIp,
            String reason,
            Function<UUID, T> work
    ) {
        UUID targetUserId = parseUuid(rawTargetId);
        try {
            T result = work.apply(targetUserId);
            auditLogger.record(action, caller.userId(), caller.role(), targetUserId,
                    AuditEntry.RESULT_SUCCESS, clientIp, reason);
            return result;
        } catch (RuntimeException ex) {
            auditLogger.record(action, caller.userId(), caller.role(), targetUserId,
                    AuditEntry.RESULT_FAILURE, clientIp, reason);
            throw ex;
        }
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || !UUID_PATTERN.matcher(raw).matches()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static StudentSummaryDto toSummary(AdminStudentRecord record) {
        return new StudentSummaryDto(
                record.id().toString(),
                MaskedEmail.mask(record.email()),
                record.displayName(),
                record.status().name(),
                record.role().name(),
                formatUtc(record.createdAt()),
                formatUtc(record.lastLoginAt())
        );
    }

    private static StudentDetailDto toDetail(AdminStudentRecord record) {
        return new StudentDetailDto(
                record.id().toString(),
                MaskedEmail.mask(record.email()),
                record.displayName(),
                record.status().name(),
                record.role().name(),
                record.timezone(),
                record.locale(),
                formatUtc(record.createdAt()),
                formatUtc(record.lastLoginAt()),
                record.activeSessionCount()
        );
    }

    private static int totalPages(long totalElements, int size) {
        if (totalElements <= 0) {
            return 0;
        }
        return (int) ((totalElements + size - 1) / size);
    }

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record AdminCaller(UUID userId, String role) {
    }

    /** Rendered CSV bytes plus the UTC-timestamped attachment filename. */
    public record ExportFile(byte[] content, String filename) {
    }
}
