package com.ielts.platform.business.goals.service;

import com.ielts.platform.business.goals.domain.LearningGoalsRow;
import com.ielts.platform.business.goals.dto.LearningGoalsDto;
import com.ielts.platform.business.goals.dto.UpdateGoalsRequest;
import com.ielts.platform.business.goals.repository.LearningGoalsRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import org.slf4j.MDC;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Learner learning goals (T38 / V17): read and replace the target scores, exam date and daily
 * study minutes of the authenticated student.
 *
 * <p>Rules:
 * <ul>
 *   <li>the learner id always comes from the validated JWT ({@link CurrentUser}); an ADMIN token is
 *       rejected by both the security chain and this service;</li>
 *   <li>{@code GET} never returns 404: an unset goal is an all-null payload;</li>
 *   <li>{@code PUT} replaces the whole goal, so omitted or null fields clear the stored value;</li>
 *   <li>scores must be 0–9 in 0.5 steps and dailyMinutes 15–720; violations use the shared
 *       400 VALIDATION_ERROR with a field detail;</li>
 *   <li>a past exam date is allowed and reported as a negative {@code daysUntilExam};</li>
 *   <li>every successful save records one {@code GOAL_UPDATE} audit row inside the transaction.</li>
 * </ul>
 */
@Service
public class GoalsService {

    public static final String ACTION_GOAL_UPDATE = "GOAL_UPDATE";

    private static final BigDecimal MIN_SCORE = BigDecimal.ZERO;
    private static final BigDecimal MAX_SCORE = new BigDecimal("9");
    private static final BigDecimal SCORE_STEP = new BigDecimal("0.5");
    private static final int MIN_DAILY_MINUTES = 15;
    private static final int MAX_DAILY_MINUTES = 720;
    private static final int MAX_TRACE_ID_LENGTH = 32;
    private static final String FALLBACK_TIMEZONE = "Asia/Shanghai";
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final LearningGoalsRepository repository;
    private final AuditLogRepository auditLogRepository;

    public GoalsService(
            LearningGoalsRepository repository,
            AuditLogRepository auditLogRepository
    ) {
        this.repository = repository;
        this.auditLogRepository = auditLogRepository;
    }

    /** Returns the learner's goal; an unset goal yields an all-null payload with status 200. */
    @PreAuthorize("hasRole('STUDENT')")
    public LearningGoalsDto getGoals() {
        UUID userId = requireStudentId();
        return loadGoals(userId);
    }

    /** Replaces the whole goal of the learner and records a {@code GOAL_UPDATE} audit row. */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public LearningGoalsDto updateGoals(UpdateGoalsRequest request, String clientIp) {
        UUID userId = requireStudentId();
        UpdateGoalsRequest body = request == null
                ? new UpdateGoalsRequest(null, null, null, null, null, null, null)
                : request;

        BigDecimal targetOverall = normalizeScore(body.targetOverall(), "targetOverall");
        BigDecimal targetListening = normalizeScore(body.targetListening(), "targetListening");
        BigDecimal targetReading = normalizeScore(body.targetReading(), "targetReading");
        BigDecimal targetWriting = normalizeScore(body.targetWriting(), "targetWriting");
        BigDecimal targetSpeaking = normalizeScore(body.targetSpeaking(), "targetSpeaking");
        Integer dailyMinutes = normalizeDailyMinutes(body.dailyMinutes());
        LocalDate examDate = parseExamDate(body.examDate());
        requireNotPastExamDate(examDate, userId);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        LearningGoalsRow row = new LearningGoalsRow(
                userId,
                targetOverall,
                targetListening,
                targetReading,
                targetWriting,
                targetSpeaking,
                examDate,
                dailyMinutes,
                now,
                now);
        repository.upsertGoals(row);

        String note = isCleared(row) ? "Learning goals cleared." : "Learning goals updated.";
        recordAudit(userId, clientIp, note);

        ZoneId zone = resolveZone(repository.findUserTimezone(userId));
        return toDto(row, zone);
    }

    private LearningGoalsDto loadGoals(UUID userId) {
        LearningGoalsRow row = repository.findGoals(userId).orElse(null);
        if (row == null) {
            return new LearningGoalsDto(null, null, null, null, null, null, null, null, null);
        }
        ZoneId zone = resolveZone(repository.findUserTimezone(userId));
        return toDto(row, zone);
    }

    private static LearningGoalsDto toDto(LearningGoalsRow row, ZoneId zone) {
        Long daysUntilExam = row.examDate() == null
                ? null
                : ChronoUnit.DAYS.between(LocalDate.now(zone), row.examDate());
        return new LearningGoalsDto(
                row.targetOverall(),
                row.targetListening(),
                row.targetReading(),
                row.targetWriting(),
                row.targetSpeaking(),
                row.examDate() == null ? null : row.examDate().toString(),
                row.dailyMinutes(),
                daysUntilExam,
                row.updatedAt() == null ? null : UTC_SECONDS.format(row.updatedAt()));
    }

    private static boolean isCleared(LearningGoalsRow row) {
        return row.targetOverall() == null
                && row.targetListening() == null
                && row.targetReading() == null
                && row.targetWriting() == null
                && row.targetSpeaking() == null
                && row.examDate() == null
                && row.dailyMinutes() == null;
    }

    private static BigDecimal normalizeScore(BigDecimal value, String field) {
        if (value == null) {
            return null;
        }
        if (value.compareTo(MIN_SCORE) < 0 || value.compareTo(MAX_SCORE) > 0) {
            throw AuthException.validation(field, "Must be between 0 and 9.");
        }
        if (value.remainder(SCORE_STEP).compareTo(BigDecimal.ZERO) != 0) {
            throw AuthException.validation(field, "Must be a multiple of 0.5.");
        }
        return value.setScale(1, RoundingMode.UNNECESSARY);
    }

    private static Integer normalizeDailyMinutes(Integer value) {
        if (value == null) {
            return null;
        }
        if (value < MIN_DAILY_MINUTES || value > MAX_DAILY_MINUTES) {
            throw AuthException.validation("dailyMinutes", "Must be between 15 and 720.");
        }
        return value;
    }

    private static LocalDate parseExamDate(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.strip();
        if (value.isEmpty()) {
            throw AuthException.validation("examDate", "Must be a date in YYYY-MM-DD format.");
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ex) {
            throw AuthException.validation("examDate", "Must be a date in YYYY-MM-DD format.");
        }
    }

    /**
     * Exam date must not be in the past: a study plan can only point at today or a later day.
     * The comparison uses the learner's own timezone so "today" matches what the learner sees.
     */
    private void requireNotPastExamDate(LocalDate examDate, UUID userId) {
        if (examDate == null) {
            return;
        }
        ZoneId zone = resolveZone(repository.findUserTimezone(userId));
        if (examDate.isBefore(LocalDate.now(zone))) {
            throw AuthException.validation("examDate", "考试日期不能早于今天，请选择今天或之后的日期");
        }
    }

    /** Resolves an IANA timezone id, falling back to Asia/Shanghai when missing or invalid. */
    public static ZoneId resolveZone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return ZoneId.of(FALLBACK_TIMEZONE);
        }
        try {
            return ZoneId.of(timezone.strip());
        } catch (DateTimeException ex) {
            return ZoneId.of(FALLBACK_TIMEZONE);
        }
    }

    private void recordAudit(UUID actorUserId, String clientIp, String note) {
        String traceId = MDC.get("trace_id");
        auditLogRepository.record(new AuditEntry(
                UUID.randomUUID(),
                actorUserId,
                UserRole.STUDENT.name(),
                ACTION_GOAL_UPDATE,
                null,
                AuditEntry.RESULT_SUCCESS,
                clientIp,
                traceId == null || traceId.length() > MAX_TRACE_ID_LENGTH ? null : traceId,
                note,
                Instant.now()));
    }

    private UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            // Defense in depth: ADMIN tokens are rejected here even if the HTTP rule were relaxed.
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }
}
