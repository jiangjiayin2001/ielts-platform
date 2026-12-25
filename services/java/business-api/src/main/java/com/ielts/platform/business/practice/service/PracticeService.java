package com.ielts.platform.business.practice.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeDrillFacet;
import com.ielts.platform.business.practice.domain.PracticeDrillStatus;
import com.ielts.platform.business.practice.domain.PracticeException;
import com.ielts.platform.business.practice.domain.PracticeGrader;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionSetProgressRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.domain.QuestionTypeLabels;
import com.ielts.platform.business.practice.dto.PracticeAnswerSubmission;
import com.ielts.platform.business.practice.dto.PracticeDrillLastResultDto;
import com.ielts.platform.business.practice.dto.PracticeHistoryDataDto;
import com.ielts.platform.business.practice.dto.PracticeHistoryItemDto;
import com.ielts.platform.business.practice.dto.PracticeQuestionDto;
import com.ielts.platform.business.practice.dto.PracticeQuestionSetFacetsDto;
import com.ielts.platform.business.practice.dto.PracticeResultDataDto;
import com.ielts.platform.business.practice.dto.PracticeResultDto;
import com.ielts.platform.business.practice.dto.PracticeResultItemDto;
import com.ielts.platform.business.practice.dto.PracticeSessionDataDto;
import com.ielts.platform.business.practice.dto.PracticeSessionDto;
import com.ielts.platform.business.practice.dto.QuestionSetListDataDto;
import com.ielts.platform.business.practice.dto.QuestionSetSummaryDto;
import com.ielts.platform.business.practice.dto.StartPracticeRequest;
import com.ielts.platform.business.practice.dto.SubmitPracticeRequest;
import com.ielts.platform.business.practice.repository.PracticeRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Student practice slice (M1-2): list question sets, start an attempt, submit it, read the result.
 *
 * <p>Security invariants:
 * <ul>
 *   <li>the learner id always comes from the validated JWT ({@link CurrentUser}), never from the
 *       request body or query string;</li>
 *   <li>every read and write is scoped by {@code user_id}, so a session id belonging to another
 *       learner is reported as 404 instead of 403 (no existence leak);</li>
 *   <li>answers and explanations are not serialized before submission: pre-submit DTOs carry only
 *       prompt and options;</li>
 *   <li>the {@code IN_PROGRESS -> SUBMITTED} transition is a single conditional UPDATE (ADR 0004),
 *       and the answer rows are inserted inside the same transaction, so a double submit can never
 *       grade or persist an attempt twice.</li>
 * </ul>
 */
@Service
public class PracticeService {

    private static final int DEFAULT_HISTORY_LIMIT = 20;
    private static final int MAX_HISTORY_LIMIT = 50;
    private static final int DEFAULT_DRILL_LIMIT = 50;
    private static final int MAX_DRILL_LIMIT = 200;
    private static final int MAX_SCENE_LENGTH = 32;
    private static final int MAX_SOURCE_LABEL_LENGTH = 120;
    private static final int MAX_ID_LENGTH = 36;
    // 作文可能达到数百词，答案上限按字符放宽；简答/单选/判断不受影响。
    private static final int MAX_ANSWER_LENGTH = 5000;
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final Pattern TEST_LABEL_PATTERN =
            Pattern.compile("(?i)\\btest\\s*(\\d+)\\b");

    private final PracticeRepository repository;
    private final ObjectMapper objectMapper;
    private final QuestionSetCache questionSetCache;

    public PracticeService(
            PracticeRepository repository,
            ObjectMapper objectMapper,
            QuestionSetCache questionSetCache
    ) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.questionSetCache = questionSetCache;
    }

    /** Backwards-compatible entry point (no filters) used by older callers/tests. */
    @PreAuthorize("hasRole('STUDENT')")
    public QuestionSetListDataDto listQuestionSets() {
        return listQuestionSets(null, null, null, null, null, null, null);
    }

    /**
     * Learner drill list with optional filters. All filters are optional; when absent they do not
     * filter. Only published sets are returned, ordered by paperTestLabel (Test number), skill
     * (listening/reading/writing/speaking), sort_order and title. Progress fields are computed from
     * this learner's own sessions only.
     */
    @PreAuthorize("hasRole('STUDENT')")
    public QuestionSetListDataDto listQuestionSets(
            String rawSkill,
            String rawPaperId,
            String rawSourceLabel,
            String rawQuestionType,
            String rawScene,
            String rawStatus,
            String rawLimit
    ) {
        UUID userId = requireStudentId();
        PracticeSkill skill = optionalSkill(rawSkill);
        UUID paperId = optionalUuid(rawPaperId, "paperId");
        String sourceLabel = optionalText(rawSourceLabel, "sourceLabel", MAX_SOURCE_LABEL_LENGTH);
        QuestionType questionType = optionalQuestionType(rawQuestionType);
        String scene = optionalText(rawScene, "scene", MAX_SCENE_LENGTH);
        PracticeDrillStatus status = normalizeDrillStatus(rawStatus);
        int limit = normalizeDrillLimit(rawLimit);

        List<QuestionSetRow> rows = loadQuestionSetRows();
        Map<UUID, ProgressAggregate> progressBySet = aggregateProgress(
                repository.findQuestionSetProgress(userId));

        List<QuestionSetRow> filtered = rows.stream()
                .filter(QuestionSetRow::published)
                .filter(row -> skill == null || row.skill() == skill)
                .filter(row -> paperId == null || paperId.equals(row.paperId()))
                .filter(row -> sourceLabel == null || sourceLabel.equalsIgnoreCase(row.sourceLabel()))
                .filter(row -> questionType == null || row.questionTypes().contains(questionType))
                .filter(row -> scene == null || scene.equals(row.scene()))
                .filter(row -> matchesStatus(status, progressBySet.get(row.id())))
                .sorted(DRILL_ORDER)
                .limit(limit)
                .toList();

        List<QuestionSetSummaryDto> items = filtered.stream()
                .map(row -> toSummary(row, progressBySet.getOrDefault(row.id(), ProgressAggregate.EMPTY)))
                .toList();
        return new QuestionSetListDataDto(items);
    }

    /**
     * Facet values for the drill filters under one skill: source labels, scenes and Chinese question
     * type labels with the number of published sets they cover. No data yields three empty arrays
     * and {@code total = 0}.
     */
    @PreAuthorize("hasRole('STUDENT')")
    public PracticeQuestionSetFacetsDto getQuestionSetFacets(String rawSkill) {
        requireStudentId();
        PracticeSkill skill = optionalSkill(rawSkill);
        List<QuestionSetRow> rows = loadQuestionSetRows().stream()
                .filter(QuestionSetRow::published)
                .filter(row -> skill == null || row.skill() == skill)
                .toList();

        Map<String, Integer> sourceCounts = new LinkedHashMap<>();
        Map<String, Integer> sceneCounts = new LinkedHashMap<>();
        Map<QuestionType, Integer> typeCounts = new LinkedHashMap<>();
        for (QuestionSetRow row : rows) {
            String sourceLabel = trimToNull(row.sourceLabel());
            if (sourceLabel != null) {
                sourceCounts.merge(sourceLabel, 1, Integer::sum);
            }
            String scene = trimToNull(row.scene());
            if (scene != null) {
                sceneCounts.merge(scene, 1, Integer::sum);
            }
            Set<QuestionType> distinctTypes = new LinkedHashSet<>(row.questionTypes());
            for (QuestionType type : distinctTypes) {
                if (type != null) {
                    typeCounts.merge(type, 1, Integer::sum);
                }
            }
        }

        List<PracticeDrillFacet> sources = toFacets(sourceCounts);
        List<PracticeDrillFacet> scenes = toFacets(sceneCounts);
        List<PracticeDrillFacet> types = typeCounts.entrySet().stream()
                .map(entry -> new PracticeDrillFacet(
                        entry.getKey().name(),
                        QuestionTypeLabels.labelOf(entry.getKey()),
                        entry.getValue()))
                .sorted(FACET_ORDER)
                .toList();
        return new PracticeQuestionSetFacetsDto(sources, scenes, types, rows.size());
    }

    private List<QuestionSetRow> loadQuestionSetRows() {
        Optional<List<QuestionSetRow>> cached = questionSetCache.get();
        return cached.orElseGet(() -> {
            List<QuestionSetRow> loaded = repository.findQuestionSets();
            // 空列表也写入同一个 key，避免空题集反复打库（缓存穿透）。
            questionSetCache.put(loaded);
            return loaded;
        });
    }

    private static Map<UUID, ProgressAggregate> aggregateProgress(List<QuestionSetProgressRow> rows) {
        Map<UUID, ProgressAggregate> aggregates = new LinkedHashMap<>();
        if (rows == null) {
            return aggregates;
        }
        for (QuestionSetProgressRow row : rows) {
            if (row.questionSetId() == null) {
                continue;
            }
            ProgressAggregate current = aggregates.getOrDefault(row.questionSetId(), ProgressAggregate.EMPTY);
            aggregates.put(row.questionSetId(), current.merge(row));
        }
        return aggregates;
    }

    private static boolean matchesStatus(PracticeDrillStatus status, ProgressAggregate progress) {
        if (status == null || status == PracticeDrillStatus.ALL) {
            return true;
        }
        ProgressAggregate aggregate = progress == null ? ProgressAggregate.EMPTY : progress;
        boolean inProgress = aggregate.inProgressSessionId() != null;
        boolean completed = aggregate.attempts() > 0;
        return switch (status) {
            case ALL -> true;
            // Precedence: an active attempt makes the set IN_PROGRESS; otherwise a submitted
            // attempt makes it COMPLETED; a set with neither is NOT_STARTED.
            case IN_PROGRESS -> inProgress;
            case COMPLETED -> !inProgress && completed;
            case NOT_STARTED -> !inProgress && !completed;
        };
    }

    private static QuestionSetSummaryDto toSummary(QuestionSetRow row, ProgressAggregate progress) {
        return new QuestionSetSummaryDto(
                row.id().toString(),
                row.title(),
                row.skill().name(),
                row.level(),
                row.audioUrl(),
                row.scene(),
                row.difficulty(),
                row.questionCount(),
                row.questionTypes().stream().map(Enum::name).toList(),
                row.paperId() == null ? null : row.paperId().toString(),
                row.paperTitle(),
                row.sourceLabel(),
                canonicalTestLabel(row.paperTestLabel(), row.paperTitle()),
                row.partLabel(),
                row.published(),
                progress.attempts(),
                progress.lastResult(),
                progress.inProgressSessionId() == null ? null : progress.inProgressSessionId().toString(),
                progress.bestPercent(),
                row.instructions(),
                row.passageText());
    }

    private static List<PracticeDrillFacet> toFacets(Map<String, Integer> counts) {
        return counts.entrySet().stream()
                .map(entry -> new PracticeDrillFacet(entry.getKey(), entry.getKey(), entry.getValue()))
                .sorted(FACET_ORDER)
                .toList();
    }

    private static final Comparator<PracticeDrillFacet> FACET_ORDER =
            Comparator.comparingInt(PracticeDrillFacet::count).reversed()
                    .thenComparing(PracticeDrillFacet::value, Comparator.nullsLast(String::compareTo));

    private static final Comparator<QuestionSetRow> DRILL_ORDER =
            Comparator.comparingInt((QuestionSetRow row) ->
                            testNumberOrMax(canonicalTestLabel(row.paperTestLabel(), row.paperTitle())))
                    .thenComparing(
                            (QuestionSetRow row) -> canonicalTestLabel(row.paperTestLabel(), row.paperTitle()),
                            Comparator.nullsLast(Comparator.<String>naturalOrder()))
                    .thenComparingInt((QuestionSetRow row) -> row.skill().ordinal())
                    .thenComparingInt(QuestionSetRow::sortOrder)
                    .thenComparing(QuestionSetRow::title,
                            Comparator.nullsLast(Comparator.<String>naturalOrder()))
                    .thenComparing((QuestionSetRow row) -> row.id().toString());

    private static int testNumberOrMax(String testLabel) {
        if (testLabel == null) {
            return Integer.MAX_VALUE;
        }
        Matcher matcher = TEST_LABEL_PATTERN.matcher(testLabel);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group(1));
            } catch (NumberFormatException ignored) {
                return Integer.MAX_VALUE;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static String canonicalTestLabel(String rawLabel, String paperTitle) {
        String candidate = trimToNull(rawLabel);
        if (candidate == null) {
            candidate = trimToNull(paperTitle);
        }
        if (candidate == null) {
            return null;
        }
        Matcher matcher = TEST_LABEL_PATTERN.matcher(candidate);
        if (!matcher.find()) {
            return trimToNull(rawLabel);
        }
        return "Test " + matcher.group(1);
    }

    private PracticeSkill optionalSkill(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            return PracticeSkill.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("skill", "Must be LISTENING, READING, WRITING or SPEAKING.");
        }
    }

    private UUID optionalUuid(String raw, String field) {
        String value = trimToNull(raw);
        return value == null ? null : requireUuid(value, field);
    }

    private static String optionalText(String raw, String field, int maxLength) {
        String value = trimToNull(raw);
        if (value != null && value.length() > maxLength) {
            throw AuthException.validation(field, "Must be at most " + maxLength + " characters.");
        }
        return value;
    }

    private static QuestionType optionalQuestionType(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        try {
            return QuestionType.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("questionType", "Must be a valid question type.");
        }
    }

    private static PracticeDrillStatus normalizeDrillStatus(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return PracticeDrillStatus.ALL;
        }
        try {
            return PracticeDrillStatus.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("status", "Must be ALL, NOT_STARTED, IN_PROGRESS or COMPLETED.");
        }
    }

    private static int normalizeDrillLimit(String rawLimit) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return DEFAULT_DRILL_LIMIT;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawLimit.strip());
        } catch (NumberFormatException ex) {
            throw AuthException.validation("limit", "Must be an integer between 1 and 200.");
        }
        if (parsed < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(parsed, MAX_DRILL_LIMIT);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** Aggregated per-set learner progress needed by the drill list. */
    private record ProgressAggregate(
            int attempts,
            SubmittedSummary lastSubmitted,
            UUID inProgressSessionId,
            Instant inProgressStartedAt,
            Integer bestPercent
    ) {
        static final ProgressAggregate EMPTY = new ProgressAggregate(0, null, null, null, null);

        ProgressAggregate merge(QuestionSetProgressRow row) {
            int nextAttempts = attempts;
            SubmittedSummary nextLast = lastSubmitted;
            UUID nextInProgress = inProgressSessionId;
            Instant nextInProgressStartedAt = inProgressStartedAt;
            Integer nextBest = bestPercent;
            boolean submitted = row.status() == PracticeSessionStatus.SUBMITTED;
            int correct = row.correctCount() == null ? 0 : row.correctCount();
            Integer percent = row.gradableCount() <= 0
                    ? null
                    : Integer.valueOf((int) Math.round(correct * 100.0 / row.gradableCount()));
            if (submitted) {
                nextAttempts++;
                if (percent != null && (nextBest == null || percent > nextBest)) {
                    nextBest = percent;
                }
                SubmittedSummary candidate = new SubmittedSummary(
                        correct, row.totalQuestions(), percent, row.submittedAt(), row.sessionId());
                if (nextLast == null || isLaterSubmission(candidate, nextLast)) {
                    nextLast = candidate;
                }
            } else if (row.status() == PracticeSessionStatus.IN_PROGRESS) {
                if (isLaterInProgress(row, nextInProgress, nextInProgressStartedAt)) {
                    nextInProgress = row.sessionId();
                    nextInProgressStartedAt = row.startedAt();
                }
            }
            return new ProgressAggregate(
                    nextAttempts, nextLast, nextInProgress, nextInProgressStartedAt, nextBest);
        }

        private static boolean isLaterInProgress(
                QuestionSetProgressRow candidate,
                UUID currentSessionId,
                Instant currentStartedAt
        ) {
            if (currentSessionId == null) {
                return true;
            }
            Instant candidateAt = candidate.startedAt();
            if (candidateAt != null && currentStartedAt != null && !candidateAt.equals(currentStartedAt)) {
                return candidateAt.isAfter(currentStartedAt);
            }
            if (candidateAt != null && currentStartedAt == null) {
                return true;
            }
            if (candidateAt == null && currentStartedAt != null) {
                return false;
            }
            return candidate.sessionId().toString().compareTo(currentSessionId.toString()) > 0;
        }

        PracticeDrillLastResultDto lastResult() {
            return lastSubmitted == null
                    ? null
                    : new PracticeDrillLastResultDto(
                            lastSubmitted.correct(),
                            lastSubmitted.total(),
                            lastSubmitted.percent(),
                            formatUtc(lastSubmitted.submittedAt()),
                            lastSubmitted.sessionId().toString());
        }

        private static boolean isLaterSubmission(SubmittedSummary candidate, SubmittedSummary current) {
            Instant candidateAt = candidate.submittedAt();
            Instant currentAt = current.submittedAt();
            if (candidateAt != null && currentAt != null && !candidateAt.equals(currentAt)) {
                return candidateAt.isAfter(currentAt);
            }
            if (candidateAt != null && currentAt == null) {
                return true;
            }
            if (candidateAt == null && currentAt != null) {
                return false;
            }
            return candidate.sessionId().toString().compareTo(current.sessionId().toString()) > 0;
        }
    }

    private record SubmittedSummary(
            int correct,
            int total,
            Integer percent,
            Instant submittedAt,
            UUID sessionId
    ) {
    }

    /**
     * Read-only history of the authenticated learner's submitted attempts.
     *
     * <p>Limit strategy: absent or blank defaults to 20; values above 50 are clamped to 50 so an
     * aggressive client still receives a bounded response; non-numeric values and values below 1
     * fail with the shared {@code VALIDATION_ERROR}. Only {@code limit} is used (no offset),
     * avoiding deep-pagination scans on the {@code (user_id, started_at)} index.
     */
    @PreAuthorize("hasRole('STUDENT')")
    public PracticeHistoryDataDto getHistory(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeHistoryLimit(rawLimit);
        List<PracticeHistoryItemDto> items = repository.findSubmittedHistory(
                userId, PracticeSessionStatus.SUBMITTED.toDatabase(), limit).stream()
                .map(PracticeService::toHistoryItem)
                .toList();
        return new PracticeHistoryDataDto(items);
    }

    private static int normalizeHistoryLimit(String rawLimit) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return DEFAULT_HISTORY_LIMIT;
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
        return Math.min(parsed, MAX_HISTORY_LIMIT);
    }

    /** Shared with the administrator student-history endpoint so both use the same score rules. */
    public static PracticeHistoryItemDto toHistoryItem(PracticeHistoryRow row) {
        // 分母只用可判分题：写作/口语这类不自动判分的题不能算“答错”，全不可判分时给 null，
        // 前端据此显示“待评分”而不是 0%。
        Integer scorePercent = null;
        if (row.gradableCount() > 0) {
            int correct = row.correctCount() == null ? 0 : row.correctCount();
            scorePercent = (int) Math.round(correct * 100.0 / row.gradableCount());
        }
        return new PracticeHistoryItemDto(
                row.sessionId().toString(),
                row.questionSetTitle(),
                row.skill(),
                formatUtc(row.submittedAt()),
                row.totalQuestions(),
                row.correctCount(),
                scorePercent,
                row.elapsedSeconds());
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public PracticeSessionDataDto startSession(StartPracticeRequest request) {
        UUID userId = requireStudentId();
        UUID questionSetId = requireUuid(request == null ? null : request.questionSetId(), "questionSetId");
        QuestionSetRow questionSet = repository.findQuestionSet(questionSetId)
                .orElseThrow(PracticeException::questionSetNotFound);
        List<QuestionRow> questions = repository.findQuestions(questionSetId);
        if (questions.isEmpty()) {
            // A set without questions cannot be practised; expose it exactly like a missing set.
            throw PracticeException.questionSetNotFound();
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        PracticeSessionRow session = new PracticeSessionRow(
                UUID.randomUUID(),
                userId,
                questionSet.id(),
                PracticeSessionStatus.IN_PROGRESS,
                questions.size(),
                null,
                null,
                now,
                null);
        repository.createSession(session);
        return new PracticeSessionDataDto(toSessionDto(session), toQuestionDtos(questions));
    }

    @PreAuthorize("hasRole('STUDENT')")
    public PracticeSessionDataDto getSession(String rawSessionId) {
        UUID userId = requireStudentId();
        PracticeSessionRow session = loadSession(rawSessionId, userId);
        List<QuestionRow> questions = repository.findQuestions(session.questionSetId());
        return new PracticeSessionDataDto(toSessionDto(session), toQuestionDtos(questions));
    }

    /** Results of an already submitted attempt; 409 while it is still in progress. */
    @PreAuthorize("hasRole('STUDENT')")
    public PracticeResultDataDto getResult(String rawSessionId) {
        UUID userId = requireStudentId();
        PracticeSessionRow session = loadSession(rawSessionId, userId);
        if (session.status() != PracticeSessionStatus.SUBMITTED) {
            throw PracticeException.sessionNotSubmitted();
        }
        List<QuestionRow> questions = repository.findQuestions(session.questionSetId());
        return buildResult(session, questions);
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public PracticeResultDataDto submitSession(String rawSessionId, SubmitPracticeRequest request) {
        UUID userId = requireStudentId();
        PracticeSessionRow session = loadSession(rawSessionId, userId);
        if (session.status() == PracticeSessionStatus.SUBMITTED) {
            throw PracticeException.sessionAlreadySubmitted();
        }

        List<QuestionRow> questions = repository.findQuestions(session.questionSetId());
        Map<UUID, QuestionRow> questionsById = new LinkedHashMap<>();
        for (QuestionRow question : questions) {
            questionsById.put(question.id(), question);
        }

        Map<UUID, String> submitted = validateSubmissions(request, questionsById);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);

        List<PracticeAnswerRow> answerRows = new ArrayList<>(questions.size());
        int correctCount = 0;
        for (QuestionRow question : questions) {
            String given = submitted.get(question.id());
            boolean gradable = question.type().gradable();
            Boolean correct = gradable ? isCorrect(question, given) : null;
            if (Boolean.TRUE.equals(correct)) {
                correctCount++;
            }
            answerRows.add(new PracticeAnswerRow(
                    UUID.randomUUID(),
                    session.id(),
                    question.id(),
                    writeAnswer(given),
                    correct,
                    now));
        }

        int elapsedSeconds = resolveElapsedSeconds(request, session, now);
        int affected = repository.submitSession(session.id(), userId, correctCount, elapsedSeconds, now);
        if (affected == 0) {
            // Lost the race against a concurrent submit, or the attempt is no longer in progress:
            // report the conflict without inserting any answer row.
            repository.findSession(session.id(), userId).orElseThrow(PracticeException::sessionNotFound);
            throw PracticeException.sessionAlreadySubmitted();
        }
        repository.createAnswers(answerRows);

        PracticeSessionRow submittedSession = new PracticeSessionRow(
                session.id(),
                session.userId(),
                session.questionSetId(),
                PracticeSessionStatus.SUBMITTED,
                session.totalQuestions(),
                correctCount,
                elapsedSeconds,
                session.startedAt(),
                now);
        return buildResult(submittedSession, questions, answerRows);
    }

    private PracticeSessionRow loadSession(String rawSessionId, UUID userId) {
        UUID sessionId = requireUuid(rawSessionId, "sessionId");
        PracticeSessionRow session = repository.findSession(sessionId, userId)
                .orElseThrow(PracticeException::sessionNotFound);
        if (session.questionSetId() == null) {
            // Whole-paper attempts live under /api/v1/papers; never expose them here as a broken set.
            throw PracticeException.sessionNotFound();
        }
        return session;
    }

    private Map<UUID, String> validateSubmissions(
            SubmitPracticeRequest request,
            Map<UUID, QuestionRow> questionsById
    ) {
        if (request == null || request.answers() == null || request.answers().isEmpty()) {
            throw AuthException.validation("answers", "Must contain one answer per question.");
        }
        Map<UUID, String> submitted = new LinkedHashMap<>();
        for (PracticeAnswerSubmission answer : request.answers()) {
            UUID questionId = requireUuid(answer.questionId(), "answers.questionId");
            QuestionRow question = questionsById.get(questionId);
            if (question == null) {
                // Answers to questions outside this set are rejected, not silently dropped.
                throw AuthException.validation("answers.questionId", "Must belong to this question set.");
            }
            // Graded answers are canonicalised (trim + upper case) for comparison; essay / speaking
            // answers are stored as the learner wrote them, only trimming outer whitespace.
            String raw = answer.answer();
            String value = question.type().gradable()
                    ? normalizeAnswer(raw)
                    : (raw == null ? null : raw.strip());
            if (value == null || value.isEmpty()) {
                throw AuthException.validation("answers.answer", "Must not be blank.");
            }
            if (value.length() > MAX_ANSWER_LENGTH) {
                throw AuthException.validation("answers.answer", "Must be at most 5000 characters.");
            }
            if (submitted.put(questionId, value) != null) {
                throw AuthException.validation("answers.questionId", "Must appear only once.");
            }
        }
        if (submitted.size() != questionsById.size()) {
            throw AuthException.validation("answers", "Must answer every question of the set.");
        }
        return submitted;
    }

    private static int resolveElapsedSeconds(SubmitPracticeRequest request, PracticeSessionRow session, Instant now) {
        if (request != null && request.elapsedSeconds() != null) {
            return request.elapsedSeconds();
        }
        long seconds = Duration.between(session.startedAt(), now).getSeconds();
        return (int) Math.clamp(seconds, 0L, 86_400L);
    }

    private boolean isCorrect(QuestionRow question, String normalizedGiven) {
        QuestionAnswer expected = readAnswer(question);
        if (expected == null || expected.isEmpty()) {
            throw PracticeException.dataCorrupt();
        }
        if (normalizedGiven == null) {
            return false;
        }
        return PracticeGrader.isCorrect(
                question.type(),
                readContent(question),
                expected,
                new QuestionAnswer(normalizedGiven, List.of()));
    }

    private PracticeResultDataDto buildResult(PracticeSessionRow session, List<QuestionRow> questions) {
        return buildResult(session, questions, null);
    }

    /** {@code answersOverride} lets submitSession reuse the rows it just graded instead of re-reading them. */
    private PracticeResultDataDto buildResult(
            PracticeSessionRow session,
            List<QuestionRow> questions,
            List<PracticeAnswerRow> answersOverride
    ) {
        List<PracticeAnswerRow> answers =
                answersOverride != null ? answersOverride : repository.findAnswers(session.id());
        Map<UUID, PracticeAnswerRow> answersByQuestion = new LinkedHashMap<>();
        for (PracticeAnswerRow answer : answers) {
            answersByQuestion.put(answer.questionId(), answer);
        }

        List<PracticeResultItemDto> items = new ArrayList<>(questions.size());
        int gradableCount = 0;
        for (QuestionRow question : questions) {
            PracticeAnswerRow answer = answersByQuestion.get(question.id());
            boolean gradable = question.type().gradable();
            if (gradable) {
                gradableCount++;
            }
            QuestionAnswer expected = readAnswer(question);
            Boolean correct = gradable
                    ? Boolean.valueOf(answer != null && Boolean.TRUE.equals(answer.correct()))
                    : null;
            String correctAnswer = gradable && expected != null ? answerDisplay(expected) : null;
            items.add(new PracticeResultItemDto(
                    question.id().toString(),
                    question.seq(),
                    readContent(question).prompt(),
                    answer == null ? null : readAnswerValue(answer.answerJson()),
                    correctAnswer,
                    correct,
                    gradable,
                    readExplanation(question)));
        }

        int total = session.totalQuestions();
        int correct = session.correctCount() == null ? 0 : session.correctCount();
        // scorePercent 只用可判分题数做分母；全是写作/口语等不可判分题时给 null，避免除零。
        Integer percent = gradableCount <= 0
                ? null
                : Integer.valueOf((int) Math.round(correct * 100.0 / gradableCount));
        PracticeResultDto result = new PracticeResultDto(
                session.id().toString(),
                session.status().toDatabase(),
                formatUtc(session.submittedAt()),
                total,
                correct,
                percent,
                session.elapsedSeconds());
        return new PracticeResultDataDto(result, items);
    }

    private QuestionContent readContent(QuestionRow question) {
        if (question.contentJson() == null || question.contentJson().isBlank()) {
            throw PracticeException.dataCorrupt();
        }
        try {
            QuestionContent content = objectMapper.readValue(question.contentJson(), QuestionContent.class);
            if (content == null || content.prompt() == null || content.prompt().isBlank()) {
                throw PracticeException.dataCorrupt();
            }
            return content;
        } catch (JacksonException ex) {
            throw PracticeException.dataCorrupt();
        }
    }

    private QuestionAnswer readAnswer(QuestionRow question) {
        if (question.answerJson() == null || question.answerJson().isBlank()) {
            throw PracticeException.dataCorrupt();
        }
        try {
            return objectMapper.readValue(question.answerJson(), QuestionAnswer.class);
        } catch (JacksonException ex) {
            throw PracticeException.dataCorrupt();
        }
    }

    private String readExplanation(QuestionRow question) {
        if (question.explanationJson() == null || question.explanationJson().isBlank()) {
            return null;
        }
        try {
            QuestionExplanation explanation =
                    objectMapper.readValue(question.explanationJson(), QuestionExplanation.class);
            return explanation == null ? null : explanation.text();
        } catch (JacksonException ex) {
            // An unreadable explanation must not fail the whole attempt; the score stays authoritative.
            return null;
        }
    }

    private String writeAnswer(String value) {
        try {
            return objectMapper.writeValueAsString(new QuestionAnswer(value));
        } catch (JacksonException ex) {
            throw PracticeException.dataCorrupt();
        }
    }

    private String readAnswerValue(String answerJson) {
        if (answerJson == null || answerJson.isBlank()) {
            return null;
        }
        try {
            QuestionAnswer answer = objectMapper.readValue(answerJson, QuestionAnswer.class);
            return answer == null ? null : answerDisplay(answer);
        } catch (JacksonException ex) {
            return null;
        }
    }

    /** Single-value answers display their value; multi-value answers join with " / ". */
    private static String answerDisplay(QuestionAnswer answer) {
        if (answer == null) {
            return null;
        }
        if (answer.value() != null) {
            return answer.value();
        }
        if (answer.values().isEmpty()) {
            return null;
        }
        return String.join(" / ", answer.values());
    }

    /**
     * Canonical comparison form: trimmed, internal whitespace collapsed, upper-cased. Option keys
     * ({@code a} vs {@code A}), verdict tokens and short answers are therefore compared the way a
     * learner would expect, without accepting a different answer.
     */
    private static String normalizeAnswer(String raw) {
        if (raw == null) {
            return null;
        }
        String collapsed = raw.strip().replaceAll("\\s+", " ");
        return collapsed.isEmpty() ? null : collapsed.toUpperCase(Locale.ROOT);
    }

    private UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            // Defense in depth: ADMIN tokens are rejected here even if the HTTP rule were relaxed.
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }

    private static UUID requireUuid(String raw, String field) {
        if (raw == null || raw.length() > MAX_ID_LENGTH || !UUID_PATTERN.matcher(raw).matches()) {
            throw AuthException.validation(field, "Must be a valid UUID.");
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation(field, "Must be a valid UUID.");
        }
    }

    private List<PracticeQuestionDto> toQuestionDtos(List<QuestionRow> questions) {
        List<PracticeQuestionDto> items = new ArrayList<>(questions.size());
        for (QuestionRow question : questions) {
            QuestionContent content = readContent(question);
            items.add(new PracticeQuestionDto(
                    question.id().toString(),
                    question.seq(),
                    question.type().name(),
                    content.prompt(),
                    content.options(),
                    content.minWords(),
                    content.part(),
                    content.bulletPoints()));
        }
        return items;
    }

    private static PracticeSessionDto toSessionDto(PracticeSessionRow session) {
        Integer percent = null;
        if (session.status() == PracticeSessionStatus.SUBMITTED && session.totalQuestions() > 0) {
            int correct = session.correctCount() == null ? 0 : session.correctCount();
            percent = (int) Math.round(correct * 100.0 / session.totalQuestions());
        }
        return new PracticeSessionDto(
                session.id().toString(),
                session.questionSetId() == null ? null : session.questionSetId().toString(),
                session.status().toDatabase(),
                formatUtc(session.startedAt()),
                formatUtc(session.submittedAt()),
                session.totalQuestions(),
                session.correctCount(),
                session.elapsedSeconds(),
                percent);
    }

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }
}
