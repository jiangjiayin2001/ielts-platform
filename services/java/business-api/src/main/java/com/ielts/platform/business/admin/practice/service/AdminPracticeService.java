package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeLicenseStatus;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetLevel;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetRow;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetDetailDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetListDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetSummaryDto;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionSetRequest;
import com.ielts.platform.business.admin.practice.dto.PatchQuestionRequest;
import com.ielts.platform.business.admin.practice.repository.AdminPracticeRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Administrator question-bank management: read, create, edit and delete questions.
 *
 * <p>Security invariants: every method requires {@code ROLE_ADMIN} both via HTTP rules and
 * {@code @PreAuthorize} + {@link CurrentUser#requireAdmin()}; keyword LIKE patterns are escaped and
 * bound as parameters; JSON and enum inputs are validated before touching persistence; audit rows
 * are written inside the business transaction (unlike {@code AuthAuditLogger}, whose
 * {@code NOT_SUPPORTED} propagation deliberately writes outside the caller's transaction).
 *
 * <p>Concurrency strategy for question writes: {@code SELECT ... FOR UPDATE} on the parent
 * {@code question_sets} row serializes seq allocation and compaction per question set, so
 * {@code MAX(seq) + 1} stays consistent with {@code UNIQUE(question_set_id, seq)}. The residual
 * {@link DuplicateKeyException} catch translates any unique-key race into 409 instead of 500.
 */
@Service
public class AdminPracticeService {

    public static final String ACTION_QUESTION_SET_CREATE = "ADMIN_QUESTION_SET_CREATE";
    public static final String ACTION_QUESTION_CREATE = "ADMIN_QUESTION_CREATE";
    public static final String ACTION_QUESTION_UPDATE = "ADMIN_QUESTION_UPDATE";
    public static final String ACTION_QUESTION_DELETE = "ADMIN_QUESTION_DELETE";

    private static final int DEFAULT_LIMIT = 20;
    private static final int MAX_LIMIT = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MAX_TITLE_LENGTH = 120;
    private static final int MAX_TRACE_ID_LENGTH = 32;
    private static final int MAX_ID_LENGTH = 36;
    private static final int MAX_AUDIO_URL_LENGTH = 512;
    private static final int MAX_PART_LABEL_LENGTH = 32;
    private static final int MAX_INSTRUCTIONS_LENGTH = 1000;
    private static final int MAX_PASSAGE_TEXT_LENGTH = 20000;
    private static final int MAX_SCENE_LENGTH = 32;
    private static final int MAX_SOURCE_LABEL_LENGTH = 64;
    private static final int MIN_SORT_ORDER = 0;
    private static final int MAX_SORT_ORDER = 9999;
    private static final String QUESTION_TYPE_MESSAGE =
            "Must be SINGLE_CHOICE, MULTIPLE_ANSWER, TRUE_FALSE_NOT_GIVEN, YES_NO_NOT_GIVEN, "
                    + "MATCHING, COMPLETION, SHORT_ANSWER, ESSAY or SPEAKING_PROMPT.";
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final AdminPracticeRepository repository;
    private final AuditLogRepository auditLogRepository;
    private final QuestionPayloadValidator payloadValidator;
    private final QuestionSetCache questionSetCache;

    public AdminPracticeService(
            AdminPracticeRepository repository,
            AuditLogRepository auditLogRepository,
            ObjectMapper objectMapper,
            QuestionSetCache questionSetCache
    ) {
        this.repository = repository;
        this.auditLogRepository = auditLogRepository;
        this.payloadValidator = new QuestionPayloadValidator(objectMapper);
        this.questionSetCache = questionSetCache;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public AdminQuestionSetListDataDto listQuestionSets(Integer rawLimit, String rawKeyword, String clientIp) {
        requireAdmin();
        int limit = normalizeLimit(rawLimit);
        String keyword = normalizeKeyword(rawKeyword);
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);
        List<AdminQuestionSetSummaryDto> items = repository.findQuestionSets(pattern, limit).stream()
                .map(AdminPracticeService::toSummary)
                .toList();
        return new AdminQuestionSetListDataDto(items);
    }

    /**
     * A read-only transaction keeps the question-set row and its questions in the same snapshot,
     * so the count and the question list cannot disagree under concurrent question appends.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminQuestionSetDataDto getQuestionSet(String rawQuestionSetId, String clientIp) {
        requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        AdminQuestionSetRow row = repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminPracticeService::questionSetNotFound);
        List<AdminQuestionDto> questions = repository.findQuestions(questionSetId).stream()
                .map(AdminPracticeService::toQuestionDto)
                .toList();
        return new AdminQuestionSetDataDto(toDetail(row, questions));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionSetDataDto createQuestionSet(CreateQuestionSetRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        String title = requireTitle(request);
        PracticeSkill skill = requireSkill(request);
        AdminQuestionSetLevel level = requireLevel(request);
        AdminPracticeLicenseStatus licenseStatus = normalizeLicenseStatus(request);
        String audioUrl = normalizeAudioUrl(request);
        String partLabel = optionalText(request == null ? null : request.partLabel(),
                "partLabel", MAX_PART_LABEL_LENGTH);
        String instructions = optionalText(request == null ? null : request.instructions(),
                "instructions", MAX_INSTRUCTIONS_LENGTH);
        String passageText = optionalMultilineText(request == null ? null : request.passageText());
        String scene = optionalText(request == null ? null : request.scene(),
                "scene", MAX_SCENE_LENGTH);
        String difficulty = normalizeDifficulty(request == null ? null : request.difficulty());
        int sortOrder = normalizeSortOrder(request == null ? null : request.sortOrder());
        boolean published = request == null || request.published() == null || request.published();
        String sourceLabel = optionalText(request == null ? null : request.sourceLabel(),
                "sourceLabel", MAX_SOURCE_LABEL_LENGTH);

        AdminQuestionSetRow row = new AdminQuestionSetRow(
                UUID.randomUUID(),
                title,
                skill,
                level.name(),
                audioUrl,
                licenseStatus,
                0,
                Instant.now().truncatedTo(ChronoUnit.MILLIS),
                partLabel,
                instructions,
                passageText,
                scene,
                difficulty,
                sortOrder,
                published,
                sourceLabel);
        repository.createQuestionSet(row);
        recordAudit(ACTION_QUESTION_SET_CREATE, actorUserId, clientIp, row.id());
        questionSetCache.evict();
        return new AdminQuestionSetDataDto(toDetail(row, List.of()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionDto appendQuestion(
            String rawQuestionSetId,
            CreateQuestionRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        QuestionType type = requireQuestionType(request);
        String content = requireJson(request == null ? null : request.content(), "content");
        String answer = requireJson(request == null ? null : request.answer(), "answer");
        String explanation = trimToNull(request == null ? null : request.explanation());
        payloadValidator.validate(type, content, answer, explanation);

        // Row-level lock on the parent set is the primary concurrency control: it serializes
        // MAX(seq) + 1 allocation per question set while staying compatible with
        // UNIQUE(question_set_id, seq).
        repository.lockQuestionSet(questionSetId)
                .orElseThrow(AdminPracticeService::questionSetNotFound);
        int nextSeq = repository.findMaxSeq(questionSetId) + 1;
        QuestionRow question = new QuestionRow(
                UUID.randomUUID(),
                nextSeq,
                type,
                content,
                answer,
                explanation);
        try {
            repository.createQuestion(questionSetId, question, Instant.now().truncatedTo(ChronoUnit.MILLIS));
        } catch (DuplicateKeyException ex) {
            // Defensive error mapping: any residual unique-key race on uk_questions_set_seq must
            // surface as 409, never 500, and must not write a success audit row.
            throw AdminException.of(HttpStatus.CONFLICT,
                    AdminPracticeErrorCodes.QUESTION_SEQ_CONFLICT,
                    AdminPracticeErrorCodes.MESSAGE_QUESTION_SEQ_CONFLICT);
        }
        recordAudit(ACTION_QUESTION_CREATE, actorUserId, clientIp, questionSetId);
        questionSetCache.evict();
        return toQuestionDto(question);
    }

    /**
     * Edits one question in place. {@code seq} is preserved; the type may be omitted (merged with
     * the stored type) and every payload rule runs against the merged type. A question id that
     * does not belong to the path's question set is reported as 404 QUESTION_NOT_FOUND.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionDto updateQuestion(
            String rawQuestionSetId,
            String rawQuestionId,
            PatchQuestionRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        UUID questionId = requireUuid(rawQuestionId, "questionId");
        repository.lockQuestionSet(questionSetId).orElseThrow(AdminPracticeService::questionNotFound);
        QuestionRow existing = repository.findQuestion(questionSetId, questionId)
                .orElseThrow(AdminPracticeService::questionNotFound);
        QuestionType type = resolveQuestionType(request == null ? null : request.type(), existing.type());
        String content = requireJson(request == null ? null : request.content(), "content");
        String answer = requireJson(request == null ? null : request.answer(), "answer");
        String explanation = trimToNull(request == null ? null : request.explanation());
        payloadValidator.validate(type, content, answer, explanation);

        repository.updateQuestion(questionSetId, questionId, type, content, answer, explanation);
        recordAudit(ACTION_QUESTION_UPDATE, actorUserId, clientIp, questionSetId);
        questionSetCache.evict();
        return new AdminQuestionDto(
                questionId.toString(),
                existing.seq(),
                type.name(),
                content,
                answer,
                explanation);
    }

    /**
     * Deletes one question and compacts the remaining seq values into 1..N. The last remaining
     * question of a set cannot be deleted (409 QUESTION_LAST_ONE); use question-set deletion to
     * clear a set. A question that already has learner answers cannot be deleted either
     * (409 QUESTION_IN_USE): the pre-check plus the defensive foreign-key catch keep the
     * rejection deterministic instead of surfacing a 500.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionDeletedDto deleteQuestion(
            String rawQuestionSetId,
            String rawQuestionId,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        UUID questionId = requireUuid(rawQuestionId, "questionId");
        repository.lockQuestionSet(questionSetId).orElseThrow(AdminPracticeService::questionNotFound);
        List<QuestionRow> questions = repository.findQuestions(questionSetId);
        QuestionRow target = questions.stream()
                .filter(question -> question.id().equals(questionId))
                .findFirst()
                .orElseThrow(AdminPracticeService::questionNotFound);
        if (questions.size() <= 1) {
            throw AdminException.of(HttpStatus.CONFLICT,
                    AdminPracticeErrorCodes.QUESTION_LAST_ONE,
                    AdminPracticeErrorCodes.MESSAGE_QUESTION_LAST_ONE);
        }
        if (repository.questionHasAnswers(questionId)) {
            throw questionInUse();
        }
        int maxSeq = questions.stream().mapToInt(QuestionRow::seq).max().orElse(target.seq());
        try {
            repository.deleteQuestion(questionSetId, questionId);
        } catch (DataIntegrityViolationException ex) {
            // A learner answer inserted between the pre-check and the delete trips
            // fk_practice_answers_question; report the same 409 instead of leaking a 500.
            throw questionInUse();
        }
        // offset = maxSeq + 1 guarantees the temporary seqs stay above every untouched row.
        repository.compactSeqsAfterDelete(questionSetId, target.seq(), maxSeq + 1);
        recordAudit(ACTION_QUESTION_DELETE, actorUserId, clientIp, questionSetId);
        questionSetCache.evict();
        return new AdminQuestionDeletedDto(true);
    }

    private void recordAudit(String action, UUID actorUserId, String clientIp, UUID questionSetId) {
        String traceId = MDC.get("trace_id");
        auditLogRepository.record(new AuditEntry(
                UUID.randomUUID(),
                actorUserId,
                UserRole.ADMIN.name(),
                action,
                null,
                AuditEntry.RESULT_SUCCESS,
                clientIp,
                traceId == null || traceId.length() > MAX_TRACE_ID_LENGTH ? null : traceId,
                "questionSetId=" + questionSetId,
                Instant.now()
        ));
    }

    private static AdminException questionSetNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                AdminPracticeErrorCodes.QUESTION_SET_NOT_FOUND,
                AdminPracticeErrorCodes.MESSAGE_QUESTION_SET_NOT_FOUND);
    }

    private static AdminException questionNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                AdminPracticeErrorCodes.QUESTION_NOT_FOUND,
                AdminPracticeErrorCodes.MESSAGE_QUESTION_NOT_FOUND);
    }

    private static AdminException questionInUse() {
        return AdminException.of(HttpStatus.CONFLICT,
                AdminPracticeErrorCodes.QUESTION_IN_USE,
                AdminPracticeErrorCodes.MESSAGE_QUESTION_IN_USE);
    }

    private static int normalizeLimit(Integer rawLimit) {
        if (rawLimit == null) {
            return DEFAULT_LIMIT;
        }
        if (rawLimit < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(rawLimit, MAX_LIMIT);
    }

    private static String normalizeKeyword(String rawKeyword) {
        String keyword = trimToNull(rawKeyword);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw AuthException.validation("keyword", "Must be at most 100 characters.");
        }
        return keyword;
    }

    private static String requireTitle(CreateQuestionSetRequest request) {
        String title = trimToNull(request == null ? null : request.title());
        if (title == null) {
            throw AuthException.validation("title", "Must not be blank.");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw AuthException.validation("title", "Must be at most 120 characters.");
        }
        return title;
    }

    private static PracticeSkill requireSkill(CreateQuestionSetRequest request) {
        String raw = trimToNull(request == null ? null : request.skill());
        if (raw == null) {
            throw AuthException.validation("skill", "Must be LISTENING, READING, WRITING or SPEAKING.");
        }
        try {
            return PracticeSkill.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("skill", "Must be LISTENING, READING, WRITING or SPEAKING.");
        }
    }

    private static AdminQuestionSetLevel requireLevel(CreateQuestionSetRequest request) {
        String raw = trimToNull(request == null ? null : request.level());
        if (raw != null) {
            try {
                return AdminQuestionSetLevel.valueOf(raw);
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("level",
                "Must be one of " + AdminQuestionSetLevel.allowedValues() + ".");
    }

    private static AdminPracticeLicenseStatus normalizeLicenseStatus(CreateQuestionSetRequest request) {
        String raw = trimToNull(request == null ? null : request.licenseStatus());
        if (raw == null) {
            return AdminPracticeLicenseStatus.UNRATED;
        }
        try {
            return AdminPracticeLicenseStatus.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("licenseStatus", "Must be LICENSED, INTERNAL or UNRATED.");
        }
    }

    private static String normalizeAudioUrl(CreateQuestionSetRequest request) {
        String audioUrl = trimToNull(request == null ? null : request.audioUrl());
        if (audioUrl != null && audioUrl.length() > MAX_AUDIO_URL_LENGTH) {
            throw AuthException.validation("audioUrl", "Must be at most 512 characters.");
        }
        return audioUrl;
    }

    private static String optionalText(String raw, String field, int maxLength) {
        String value = trimToNull(raw);
        if (value != null && value.length() > maxLength) {
            throw AuthException.validation(field, "Must be at most " + maxLength + " characters.");
        }
        return value;
    }

    private static String optionalMultilineText(String raw) {
        if (raw == null) {
            return null;
        }
        String stripped = raw.strip();
        if (stripped.isEmpty()) {
            return null;
        }
        if (stripped.length() > MAX_PASSAGE_TEXT_LENGTH) {
            throw AuthException.validation("passageText",
                    "Must be at most " + MAX_PASSAGE_TEXT_LENGTH + " characters.");
        }
        return stripped;
    }

    private static String normalizeDifficulty(String raw) {
        String difficulty = trimToNull(raw);
        if (difficulty == null) {
            return null;
        }
        if (!"EASY".equals(difficulty) && !"MEDIUM".equals(difficulty) && !"HARD".equals(difficulty)) {
            throw AuthException.validation("difficulty", "Must be EASY, MEDIUM, HARD or null.");
        }
        return difficulty;
    }

    private static int normalizeSortOrder(Integer raw) {
        if (raw == null) {
            return 0;
        }
        if (raw < MIN_SORT_ORDER || raw > MAX_SORT_ORDER) {
            throw AuthException.validation("sortOrder", "Must be between 0 and 9999.");
        }
        return raw;
    }

    private static QuestionType requireQuestionType(CreateQuestionRequest request) {
        String raw = trimToNull(request == null ? null : request.type());
        if (raw == null) {
            throw AuthException.validation("type", QUESTION_TYPE_MESSAGE);
        }
        return parseQuestionType(raw);
    }

    /** Null means "keep the stored type"; a blank or unknown value is a 400 validation error. */
    private static QuestionType resolveQuestionType(String rawType, QuestionType fallback) {
        if (rawType == null) {
            return fallback;
        }
        return parseQuestionType(rawType.strip());
    }

    private static QuestionType parseQuestionType(String raw) {
        try {
            return QuestionType.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("type", QUESTION_TYPE_MESSAGE);
        }
    }

    private static String requireJson(String raw, String field) {
        String value = trimToNull(raw);
        if (value == null) {
            throw AuthException.validation(field, "Must be a non-empty JSON string.");
        }
        return value;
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

    private static UUID requireAdmin() {
        UUID actorUserId = CurrentUser.requireUserId();
        CurrentUser.requireAdmin();
        return actorUserId;
    }

    private static AdminQuestionSetSummaryDto toSummary(AdminQuestionSetRow row) {
        return new AdminQuestionSetSummaryDto(
                row.id().toString(),
                row.title(),
                row.skill().name(),
                row.level(),
                row.audioUrl(),
                row.questionCount(),
                row.licenseStatus().name(),
                formatUtc(row.createdAt()));
    }

    private static AdminQuestionSetDetailDto toDetail(AdminQuestionSetRow row, List<AdminQuestionDto> questions) {
        return new AdminQuestionSetDetailDto(
                row.id().toString(),
                row.title(),
                row.skill().name(),
                row.level(),
                row.audioUrl(),
                row.questionCount(),
                row.licenseStatus().name(),
                formatUtc(row.createdAt()),
                List.copyOf(questions));
    }

    private static AdminQuestionDto toQuestionDto(QuestionRow row) {
        return new AdminQuestionDto(
                row.id().toString(),
                row.seq(),
                row.type().name(),
                row.contentJson(),
                row.answerJson(),
                row.explanationJson());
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
}
