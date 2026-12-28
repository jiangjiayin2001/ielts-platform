package com.ielts.platform.business.writing.service;

import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.writing.domain.WritingException;
import com.ielts.platform.business.writing.domain.WritingReviewRow;
import com.ielts.platform.business.writing.domain.WritingReviewStatus;
import com.ielts.platform.business.writing.domain.WritingTaskType;
import com.ielts.platform.business.writing.domain.WritingTextAnalyzer;
import com.ielts.platform.business.writing.dto.ReviseWritingReviewRequest;
import com.ielts.platform.business.writing.dto.SubmitWritingReviewRequest;
import com.ielts.platform.business.writing.dto.SubmitWritingReviewResponseDto;
import com.ielts.platform.business.writing.dto.WritingComparisonCriterionDeltaDto;
import com.ielts.platform.business.writing.dto.WritingComparisonCriterionDto;
import com.ielts.platform.business.writing.dto.WritingComparisonDeltaDto;
import com.ielts.platform.business.writing.dto.WritingComparisonDto;
import com.ielts.platform.business.writing.dto.WritingComparisonSideDto;
import com.ielts.platform.business.writing.dto.WritingCriterionDto;
import com.ielts.platform.business.writing.dto.WritingReportDto;
import com.ielts.platform.business.writing.dto.WritingReviewListDataDto;
import com.ielts.platform.business.writing.dto.WritingReviewListItemDto;
import com.ielts.platform.business.writing.dto.WritingReviewStatusDataDto;
import com.ielts.platform.business.writing.repository.WritingReviewRepository;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Learner writing-review slice (T39): submit an essay, poll its asynchronous review, list own
 * reviews, submit a revision and compare two versions.
 *
 * <p>Security invariants:
 * <ul>
 *   <li>the learner id always comes from the validated JWT ({@link
 *       com.ielts.platform.business.identity.security.CurrentUser}), never from the request;</li>
 *   <li>every read is scoped by user_id, so another learner's review is reported as 404 NOT_FOUND
 *       without leaking its existence;</li>
 *   <li>ADMIN tokens are rejected by the HTTP rule and again in this service (defense in depth).
 *   </li>
 * </ul>
 */
@Service
public class WritingReviewService {
    public static final String ACTION_SUBMIT = "WRITING_REVIEW_SUBMIT";
    public static final String ACTION_REVISE = "WRITING_REVIEW_REVISE";

    private static final int MIN_ESSAY_WORDS = 30;
    private static final int DEFAULT_LIST_LIMIT = 20;
    private static final int MAX_LIST_LIMIT = 50;
    private static final int MAX_ID_LENGTH = 36;
    private static final int MAX_TRACE_ID_LENGTH = 32;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    /** Service result telling the controller whether a new task was created (202) or reused (200). */
    public record SubmitOutcome(SubmitWritingReviewResponseDto response, boolean created) {
    }

    private final WritingReviewRepository repository;
    private final ObjectMapper objectMapper;
    private final AuditLogRepository auditLogRepository;

    public WritingReviewService(
            WritingReviewRepository repository,
            ObjectMapper objectMapper,
            AuditLogRepository auditLogRepository
    ) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Submits an essay for review. Same learner + same essay hash + same version returns the
     * existing task (idempotent, 200) instead of queueing a duplicate. When {@code rootId} is
     * supplied the new task becomes the next version of that review's chain.
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public SubmitOutcome submit(SubmitWritingReviewRequest request, String clientIp) {
        UUID userId = requireStudentId();
        SubmitWritingReviewRequest body = request == null
                ? new SubmitWritingReviewRequest(null, null, null, null, null, null)
                : request;
        WritingTaskType taskType = parseTaskType(body.taskType());
        String promptText = requirePrompt(body.promptText());
        String essayText = normalizeEssay(body.essayText());
        UUID sessionId = parseOptionalUuid(body.sessionId(), "sessionId");
        UUID questionId = parseOptionalUuid(body.questionId(), "questionId");
        UUID requestedRoot = parseOptionalUuid(body.rootId(), "rootId");

        int version = 1;
        UUID chainRoot = null;
        if (requestedRoot != null) {
            WritingReviewRow previous = repository.findByIdAndUserId(requestedRoot, userId)
                    .orElseThrow(WritingException::notFound);
            chainRoot = previous.rootId() != null ? previous.rootId() : previous.id();
            version = previous.version() + 1;
        }

        String essayHash = sha256Hex(essayText);
        WritingReviewRow existing = repository.findByUserHashAndVersion(userId, essayHash, version)
                .orElse(null);
        if (existing != null) {
            return new SubmitOutcome(toSubmitResponse(existing), false);
        }

        Instant now = now();
        WritingReviewRow row = new WritingReviewRow(
                UUID.randomUUID(),
                userId,
                sessionId,
                questionId,
                taskType,
                promptText,
                essayText,
                essayHash,
                WritingTextAnalyzer.countWords(essayText),
                WritingReviewStatus.PENDING,
                0,
                now,
                chainRoot,
                version,
                null,
                null,
                null,
                null,
                now,
                now,
                null);
        try {
            repository.insert(row);
        } catch (DuplicateKeyException ex) {
            WritingReviewRow raced = repository
                    .findByUserHashAndVersion(userId, essayHash, version)
                    .orElseThrow(() -> ex);
            return new SubmitOutcome(toSubmitResponse(raced), false);
        }
        recordAudit(userId, ACTION_SUBMIT, clientIp, "Writing review submitted.");
        return new SubmitOutcome(toSubmitResponse(row), true);
    }

    /** Returns one review of the caller; another learner's review is indistinguishable from 404. */
    @PreAuthorize("hasRole('STUDENT')")
    public WritingReviewStatusDataDto getReview(String rawId) {
        UUID userId = requireStudentId();
        UUID id = requireUuid(rawId, "id");
        WritingReviewRow row = repository.findByIdAndUserId(id, userId)
                .orElseThrow(WritingException::notFound);
        WritingReportDto report = row.status() == WritingReviewStatus.COMPLETED
                ? readReport(row.reportJson())
                : null;
        return new WritingReviewStatusDataDto(
                row.id().toString(),
                row.status(),
                row.taskType(),
                row.wordCount(),
                row.version(),
                row.rootId() == null ? null : row.rootId().toString(),
                formatUtc(row.createdAt()),
                formatUtc(row.completedAt()),
                report);
    }

    /** Newest-first list of the caller's reviews; no offset paging, limit is 1..50 (default 20). */
    @PreAuthorize("hasRole('STUDENT')")
    public WritingReviewListDataDto list(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeListLimit(rawLimit);
        List<WritingReviewRow> rows = repository.findRecentByUserId(userId, limit);
        List<WritingReviewListItemDto> items = new ArrayList<>(rows.size());
        for (WritingReviewRow row : rows) {
            BigDecimal overallEstimate = null;
            if (row.status() == WritingReviewStatus.COMPLETED) {
                WritingReportDto report = readReport(row.reportJson());
                overallEstimate = report == null ? null : report.overallEstimate();
            }
            items.add(new WritingReviewListItemDto(
                    row.id().toString(),
                    row.status(),
                    row.taskType(),
                    row.wordCount(),
                    row.version(),
                    formatUtc(row.createdAt()),
                    overallEstimate));
        }
        return new WritingReviewListDataDto(items);
    }

    /**
     * Creates the next version of a review's chain: the new row keeps the prompt, task type and
     * optional session/question of the source, gets {@code rootId} pointing at the chain root and
     * {@code version + 1}. Foreign or unknown source ids are reported as 404.
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public SubmitOutcome revise(String rawId, ReviseWritingReviewRequest request, String clientIp) {
        UUID userId = requireStudentId();
        UUID id = requireUuid(rawId, "id");
        WritingReviewRow source = repository.findByIdAndUserId(id, userId)
                .orElseThrow(WritingException::notFound);
        String essayText = normalizeEssay(request == null ? null : request.essayText());
        UUID chainRoot = source.rootId() != null ? source.rootId() : source.id();
        int version = source.version() + 1;

        String essayHash = sha256Hex(essayText);
        WritingReviewRow existing = repository.findByUserHashAndVersion(userId, essayHash, version)
                .orElse(null);
        if (existing != null) {
            return new SubmitOutcome(toSubmitResponse(existing), false);
        }

        Instant now = now();
        WritingReviewRow row = new WritingReviewRow(
                UUID.randomUUID(),
                userId,
                source.sessionId(),
                source.questionId(),
                source.taskType(),
                source.promptText(),
                essayText,
                essayHash,
                WritingTextAnalyzer.countWords(essayText),
                WritingReviewStatus.PENDING,
                0,
                now,
                chainRoot,
                version,
                null,
                null,
                null,
                null,
                now,
                now,
                null);
        try {
            repository.insert(row);
        } catch (DuplicateKeyException ex) {
            WritingReviewRow raced = repository
                    .findByUserHashAndVersion(userId, essayHash, version)
                    .orElseThrow(() -> ex);
            return new SubmitOutcome(toSubmitResponse(raced), false);
        }
        recordAudit(userId, ACTION_REVISE, clientIp, "Writing review revision submitted.");
        return new SubmitOutcome(toSubmitResponse(row), true);
    }

    /** Comparison with the previous version; previous is null until that version is completed. */
    @PreAuthorize("hasRole('STUDENT')")
    public WritingComparisonDto comparison(String rawId) {
        UUID userId = requireStudentId();
        UUID id = requireUuid(rawId, "id");
        WritingReviewRow current = repository.findByIdAndUserId(id, userId)
                .orElseThrow(WritingException::notFound);
        if (current.status() != WritingReviewStatus.COMPLETED) {
            return new WritingComparisonDto(null, null, null);
        }
        WritingReportDto currentReport = readReport(current.reportJson());
        if (currentReport == null || currentReport.overallEstimate() == null) {
            return new WritingComparisonDto(null, null, null);
        }
        WritingComparisonSideDto currentSide = toComparisonSide(current, currentReport);
        WritingComparisonSideDto previousSide = null;
        WritingComparisonDeltaDto deltas = null;
        if (current.version() > 1) {
            UUID chainRoot = current.rootId() != null ? current.rootId() : current.id();
            WritingReviewRow previousRow = repository
                    .findCompletedByRootAndVersion(userId, chainRoot, current.version() - 1)
                    .orElse(null);
            WritingReportDto previousReport = previousRow == null
                    ? null
                    : readReport(previousRow.reportJson());
            if (previousRow != null && previousReport != null
                    && previousReport.overallEstimate() != null) {
                previousSide = toComparisonSide(previousRow, previousReport);
                deltas = buildDeltas(currentReport, previousReport);
            }
        }
        return new WritingComparisonDto(currentSide, previousSide, deltas);
    }

    private static SubmitWritingReviewResponseDto toSubmitResponse(WritingReviewRow row) {
        return new SubmitWritingReviewResponseDto(row.id().toString(), row.status());
    }

    private static WritingComparisonSideDto toComparisonSide(
            WritingReviewRow row,
            WritingReportDto report
    ) {
        List<WritingComparisonCriterionDto> criteria = new ArrayList<>();
        for (WritingCriterionDto criterion : report.criteria()) {
            criteria.add(new WritingComparisonCriterionDto(
                    criterion.criterion(), criterion.label(), criterion.estimate()));
        }
        return new WritingComparisonSideDto(
                row.version(), report.overallEstimate(), report.wordCount(), criteria);
    }

    private static WritingComparisonDeltaDto buildDeltas(
            WritingReportDto current,
            WritingReportDto previous
    ) {
        Map<String, BigDecimal> previousEstimates = new LinkedHashMap<>();
        for (WritingCriterionDto criterion : previous.criteria()) {
            previousEstimates.put(criterion.criterion(), criterion.estimate());
        }
        List<WritingComparisonCriterionDeltaDto> criteria = new ArrayList<>();
        for (WritingCriterionDto criterion : current.criteria()) {
            criteria.add(new WritingComparisonCriterionDeltaDto(
                    criterion.criterion(),
                    previousEstimates.get(criterion.criterion()),
                    criterion.estimate()));
        }
        BigDecimal overall = current.overallEstimate()
                .subtract(previous.overallEstimate())
                .setScale(1, RoundingMode.HALF_UP);
        int wordCountDelta = current.wordCount() - previous.wordCount();
        return new WritingComparisonDeltaDto(overall, wordCountDelta, criteria);
    }

    private void recordAudit(UUID actorUserId, String action, String clientIp, String note) {
        String traceId = MDC.get("trace_id");
        auditLogRepository.record(new AuditEntry(
                UUID.randomUUID(),
                actorUserId,
                UserRole.STUDENT.name(),
                action,
                null,
                AuditEntry.RESULT_SUCCESS,
                clientIp,
                traceId == null || traceId.length() > MAX_TRACE_ID_LENGTH ? null : traceId,
                note,
                Instant.now()));
    }

    private static WritingTaskType parseTaskType(String raw) {
        if (raw != null) {
            String value = raw.strip().toUpperCase(Locale.ROOT);
            try {
                return WritingTaskType.valueOf(value);
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("taskType", "Must be TASK1 or TASK2.");
    }

    private static String requirePrompt(String raw) {
        if (raw == null || raw.isBlank()) {
            throw AuthException.validation("promptText", "Must not be blank.");
        }
        return raw.strip();
    }

    private static String normalizeEssay(String raw) {
        if (raw == null || raw.isBlank()) {
            throw AuthException.validation("essayText", "Must contain at least 30 words.");
        }
        String value = raw.strip();
        if (WritingTextAnalyzer.countWords(value) < MIN_ESSAY_WORDS) {
            throw AuthException.validation("essayText", "Must contain at least 30 words.");
        }
        return value;
    }

    private static UUID parseOptionalUuid(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return requireUuid(raw.strip(), field);
    }

    private static UUID requireUuid(String raw, String field) {
        if (raw == null || raw.length() > MAX_ID_LENGTH) {
            throw AuthException.validation(field, "Must be a valid UUID.");
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation(field, "Must be a valid UUID.");
        }
    }

    /**
     * Absent or blank defaults to 20; values above 50 are clamped to 50 (same strategy as the
     * practice history and vocabulary endpoints); non-numeric values and values below 1 fail with
     * the shared VALIDATION_ERROR.
     */
    private static int normalizeListLimit(String rawLimit) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return DEFAULT_LIST_LIMIT;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawLimit.strip());
        } catch (NumberFormatException ex) {
            throw AuthException.validation("limit", "Must be an integer between 1 and 50.");
        }
        if (parsed < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(parsed, MAX_LIST_LIMIT);
    }

    private static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) {
                hex.append(Character.forDigit((value >> 4) & 0xF, 16));
                hex.append(Character.forDigit(value & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available.", ex);
        }
    }

    private WritingReportDto readReport(String reportJson) {
        if (reportJson == null || reportJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(reportJson, WritingReportDto.class);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Stored writing report could not be read.", ex);
        }
    }

    private UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            // Defense in depth: ADMIN tokens are rejected here even if the HTTP rule were relaxed.
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }

    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }
}
