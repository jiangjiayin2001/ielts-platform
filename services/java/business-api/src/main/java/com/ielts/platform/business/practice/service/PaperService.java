package com.ielts.platform.business.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSessionProgressRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeException;
import com.ielts.platform.business.practice.domain.PracticeGrader;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.dto.PaperAnswerInput;
import com.ielts.platform.business.practice.dto.PaperDraftAnswerDto;
import com.ielts.platform.business.practice.dto.PaperListDataDto;
import com.ielts.platform.business.practice.dto.PaperPartDto;
import com.ielts.platform.business.practice.dto.PaperResultDataDto;
import com.ielts.platform.business.practice.dto.PaperResultPartDto;
import com.ielts.platform.business.practice.dto.PaperResultQuestionDto;
import com.ielts.platform.business.practice.dto.PaperSessionDataDto;
import com.ielts.platform.business.practice.dto.PaperSessionQuestionDto;
import com.ielts.platform.business.practice.dto.PaperSkillLastResultDto;
import com.ielts.platform.business.practice.dto.PaperSkillSummaryDto;
import com.ielts.platform.business.practice.dto.PaperSummaryDto;
import com.ielts.platform.business.practice.dto.SavePaperAnswersDataDto;
import com.ielts.platform.business.practice.dto.SavePaperAnswersRequest;
import com.ielts.platform.business.practice.dto.StartPaperSessionRequest;
import com.ielts.platform.business.practice.dto.SubmitPaperRequest;
import com.ielts.platform.business.practice.repository.PaperRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Student whole-paper mock exams (T30): list papers, start/reuse one paper+skill attempt, save
 * draft answers, submit and read the graded result.
 *
 * <p>Security invariants mirror {@link PracticeService}: the learner id always comes from the JWT
 * ({@link CurrentUser}), every session read/write is scoped by {@code user_id} (a foreign session
 * is reported as 404), and pre-submit payloads never contain {@code answer_json} or explanations.
 * The {@code IN_PROGRESS -> SUBMITTED} transition stays a single conditional UPDATE (ADR 0004)
 * inside the same transaction as the answer upserts.
 */
@Service
public class PaperService {

    private static final int MAX_ID_LENGTH = 36;
    private static final int MAX_ANSWER_LENGTH = 5000;
    private static final int DEFAULT_LISTENING_SECONDS = 2400;
    private static final int DEFAULT_READING_SECONDS = 3600;
    private static final int DEFAULT_WRITING_SECONDS = 3600;
    private static final int DEFAULT_SPEAKING_SECONDS = 900;
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final PaperRepository repository;
    private final ObjectMapper objectMapper;

    public PaperService(PaperRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @PreAuthorize("hasRole('STUDENT')")
    public PaperListDataDto listPapers() {
        UUID userId = requireStudentId();
        List<ExamPaperRow> papers = repository.findPapersWithParts();
        if (papers.isEmpty()) {
            return new PaperListDataDto(List.of());
        }
        List<UUID> paperIds = papers.stream().map(ExamPaperRow::id).toList();
        Map<UUID, Map<PracticeSkill, PaperSkillSummaryRow>> summariesByPaper = new LinkedHashMap<>();
        for (PaperSkillSummaryRow summary : repository.findSkillSummaries(paperIds)) {
            summariesByPaper
                    .computeIfAbsent(summary.paperId(), ignored -> new LinkedHashMap<>())
                    .put(summary.skill(), summary);
        }
        Map<UUID, Map<PracticeSkill, SkillProgress>> progressByPaper = new LinkedHashMap<>();
        for (PaperSessionProgressRow row : repository.findPaperSessionProgress(userId)) {
            PracticeSkill skill = parseRowSkill(row.skill());
            if (skill == null) {
                continue;
            }
            progressByPaper
                    .computeIfAbsent(row.paperId(), ignored -> new LinkedHashMap<>())
                    .compute(skill, (ignoredSkill, current) ->
                            (current == null ? SkillProgress.EMPTY : current).merge(row));
        }
        List<PaperSummaryDto> items = new ArrayList<>(papers.size());
        for (ExamPaperRow paper : papers) {
            Map<PracticeSkill, PaperSkillSummaryRow> summaries =
                    summariesByPaper.getOrDefault(paper.id(), Map.of());
            Map<PracticeSkill, SkillProgress> progress =
                    progressByPaper.getOrDefault(paper.id(), Map.of());
            List<PaperSkillSummaryDto> skills = new ArrayList<>(PracticeSkill.values().length);
            // Fixed four entries in skill order (listening, reading, writing, speaking) so the
            // client can render progress for skills the paper has never attempted / does not contain.
            for (PracticeSkill skill : PracticeSkill.values()) {
                PaperSkillSummaryRow summary = summaries.get(skill);
                SkillProgress aggregate = progress.getOrDefault(skill, SkillProgress.EMPTY);
                skills.add(toSkillSummary(skill, summary, aggregate));
            }
            items.add(new PaperSummaryDto(
                    paper.id().toString(),
                    paper.title(),
                    paper.module().name(),
                    paper.description(),
                    paper.sourceLabel(),
                    paper.licenseStatus().name(),
                    skills));
        }
        return new PaperListDataDto(items);
    }

    private static PaperSkillSummaryDto toSkillSummary(
            PracticeSkill skill,
            PaperSkillSummaryRow summary,
            SkillProgress progress
    ) {
        int questionCount = summary == null ? 0 : summary.questionCount();
        int partCount = summary == null ? 0 : summary.partCount();
        Integer durationSeconds = summary == null ? null : summary.durationSeconds();
        PaperSkillLastResultDto lastResult = null;
        if (progress.last() != null) {
            SubmittedAttempt last = progress.last();
            Integer percent = last.gradableCount() <= 0
                    ? null
                    : Integer.valueOf((int) Math.round(last.correct() * 100.0 / last.gradableCount()));
            Double band = EstimatedBandTable.estimate(skill, last.correct(), last.gradableCount());
            lastResult = new PaperSkillLastResultDto(
                    last.correct(),
                    last.total(),
                    percent,
                    band,
                    formatUtc(last.submittedAt()),
                    last.sessionId() == null ? null : last.sessionId().toString());
        }
        return new PaperSkillSummaryDto(
                skill.name(),
                questionCount,
                partCount,
                effectiveDuration(skill, durationSeconds),
                progress.attempts(),
                lastResult,
                progress.inProgressSessionId() == null ? null : progress.inProgressSessionId().toString());
    }

    private static PracticeSkill parseRowSkill(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return PracticeSkill.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private record SubmittedAttempt(
            int correct,
            int total,
            int gradableCount,
            Instant submittedAt,
            UUID sessionId
    ) {
    }

    private record SkillProgress(
            int attempts,
            SubmittedAttempt last,
            UUID inProgressSessionId,
            Instant inProgressStartedAt
    ) {
        static final SkillProgress EMPTY = new SkillProgress(0, null, null, null);

        SkillProgress merge(PaperSessionProgressRow row) {
            int nextAttempts = attempts;
            SubmittedAttempt nextLast = last;
            UUID nextInProgress = inProgressSessionId;
            Instant nextInProgressStartedAt = inProgressStartedAt;
            if (row.status() == PracticeSessionStatus.SUBMITTED) {
                nextAttempts++;
                int correct = row.correctCount() == null ? 0 : row.correctCount();
                SubmittedAttempt candidate = new SubmittedAttempt(
                        correct, row.totalQuestions(), row.gradableCount(), row.submittedAt(), row.sessionId());
                if (nextLast == null || isLaterAttempt(candidate, nextLast)) {
                    nextLast = candidate;
                }
            } else if (row.status() == PracticeSessionStatus.IN_PROGRESS) {
                if (isLaterInProgress(row, nextInProgress, nextInProgressStartedAt)) {
                    nextInProgress = row.sessionId();
                    nextInProgressStartedAt = row.startedAt();
                }
            }
            return new SkillProgress(nextAttempts, nextLast, nextInProgress, nextInProgressStartedAt);
        }

        private static boolean isLaterAttempt(SubmittedAttempt candidate, SubmittedAttempt current) {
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

        private static boolean isLaterInProgress(
                PaperSessionProgressRow candidate,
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
    }

    /** Creates an IN_PROGRESS attempt or returns the learner's existing IN_PROGRESS one (idempotent). */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public PaperSessionDataDto startSession(String rawPaperId, StartPaperSessionRequest request) {
        UUID userId = requireStudentId();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        PracticeSkill skill = requireSkill(request == null ? null : request.skill());
        ExamPaperRow paper = repository.findPaper(paperId).orElseThrow(PracticeException::paperNotFound);
        List<PaperQuestionRow> questions = repository.findQuestions(paperId, skill.name());
        if (questions.isEmpty()) {
            throw PracticeException.paperNotFound();
        }
        Optional<PracticeSessionRow> existing = repository.findInProgressSession(userId, paperId, skill.name());
        if (existing.isPresent()) {
            PracticeSessionRow session = existing.get();
            return buildSessionData(session, paper, questions, repository.findAnswers(session.id()));
        }
        Integer maxDuration = repository.findMaxPartDuration(paperId, skill.name());
        int timeLimitSeconds = effectiveDuration(skill, maxDuration);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        PracticeSessionRow session = new PracticeSessionRow(
                UUID.randomUUID(),
                userId,
                null,
                PracticeSessionStatus.IN_PROGRESS,
                questions.size(),
                null,
                null,
                now,
                null,
                paperId,
                skill.name(),
                timeLimitSeconds);
        repository.createSession(session);
        return buildSessionData(session, paper, questions, List.of());
    }

    @PreAuthorize("hasRole('STUDENT')")
    public PaperSessionDataDto getSession(String rawSessionId) {
        UUID userId = requireStudentId();
        PracticeSessionRow session = loadPaperSession(rawSessionId, userId);
        ExamPaperRow paper = repository.findPaper(session.paperId())
                .orElseThrow(PracticeException::paperNotFound);
        List<PaperQuestionRow> questions = repository.findQuestions(session.paperId(), session.skill());
        return buildSessionData(session, paper, questions, repository.findAnswers(session.id()));
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public SavePaperAnswersDataDto saveDraftAnswers(String rawSessionId, SavePaperAnswersRequest request) {
        UUID userId = requireStudentId();
        PracticeSessionRow session = loadPaperSession(rawSessionId, userId);
        if (session.status() != PracticeSessionStatus.IN_PROGRESS) {
            throw PracticeException.sessionAlreadySubmitted();
        }
        if (request == null || request.answers() == null) {
            throw AuthException.validation("answers", "Must not be null.");
        }
        List<PaperQuestionRow> questions = repository.findQuestions(session.paperId(), session.skill());
        Map<UUID, QuestionAnswer> submitted = validateInputs(request.answers(), questions);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        for (Map.Entry<UUID, QuestionAnswer> entry : submitted.entrySet()) {
            repository.upsertAnswer(session.id(), entry.getKey(), writeAnswer(entry.getValue()), null, now);
        }
        return new SavePaperAnswersDataDto(submitted.size());
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public PaperResultDataDto submitSession(String rawSessionId, SubmitPaperRequest request) {
        UUID userId = requireStudentId();
        PracticeSessionRow session = loadPaperSession(rawSessionId, userId);
        if (session.status() == PracticeSessionStatus.SUBMITTED) {
            throw PracticeException.sessionAlreadySubmitted();
        }
        List<PaperQuestionRow> questions = repository.findQuestions(session.paperId(), session.skill());
        Map<UUID, QuestionAnswer> submitted = request == null || request.answers() == null
                || request.answers().isEmpty()
                ? Map.of()
                : validateInputs(request.answers(), questions);

        Map<UUID, PracticeAnswerRow> existingByQuestion = new LinkedHashMap<>();
        for (PracticeAnswerRow row : repository.findAnswers(session.id())) {
            existingByQuestion.put(row.questionId(), row);
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        List<PracticeAnswerRow> answerRows = new ArrayList<>(questions.size());
        int correctCount = 0;
        for (PaperQuestionRow question : questions) {
            QuestionAnswer effective = submitted.get(question.id());
            if (effective == null) {
                PracticeAnswerRow existing = existingByQuestion.get(question.id());
                effective = existing == null ? null : readAnswerValue(existing.answerJson());
            }
            if (effective != null && effective.isEmpty()) {
                effective = null;
            }
            boolean gradable = question.type().gradable();
            Boolean correct = null;
            if (gradable) {
                QuestionAnswer expected = readAnswer(question);
                if (expected.isEmpty()) {
                    throw PracticeException.dataCorrupt();
                }
                correct = Boolean.valueOf(effective != null && PracticeGrader.isCorrect(
                        question.type(), readContent(question), expected, effective));
                if (Boolean.TRUE.equals(correct)) {
                    correctCount++;
                }
            }
            if (gradable || effective != null) {
                String answerJson = effective == null ? "{}" : writeAnswer(effective);
                answerRows.add(new PracticeAnswerRow(
                        UUID.randomUUID(), session.id(), question.id(), answerJson, correct, now));
            }
        }

        int elapsedSeconds = resolveElapsedSeconds(session, now);
        int affected = repository.markSubmitted(session.id(), userId, correctCount, elapsedSeconds, now);
        if (affected == 0) {
            repository.findSession(session.id(), userId).orElseThrow(PracticeException::sessionNotFound);
            throw PracticeException.sessionAlreadySubmitted();
        }
        for (PracticeAnswerRow row : answerRows) {
            repository.upsertAnswer(session.id(), row.questionId(), row.answerJson(), row.correct(), now);
        }

        PracticeSessionRow submittedSession = new PracticeSessionRow(
                session.id(),
                session.userId(),
                null,
                PracticeSessionStatus.SUBMITTED,
                session.totalQuestions(),
                correctCount,
                elapsedSeconds,
                session.startedAt(),
                now,
                session.paperId(),
                session.skill(),
                session.timeLimitSeconds());
        return buildResult(submittedSession, questions, answerRows);
    }

    @PreAuthorize("hasRole('STUDENT')")
    public PaperResultDataDto getResult(String rawSessionId) {
        UUID userId = requireStudentId();
        PracticeSessionRow session = loadPaperSession(rawSessionId, userId);
        if (session.status() != PracticeSessionStatus.SUBMITTED) {
            throw PracticeException.sessionNotSubmitted();
        }
        List<PaperQuestionRow> questions = repository.findQuestions(session.paperId(), session.skill());
        return buildResult(session, questions, repository.findAnswers(session.id()));
    }

    // --- helpers ---

    private PracticeSessionRow loadPaperSession(String rawSessionId, UUID userId) {
        UUID sessionId = requireUuid(rawSessionId, "sessionId");
        PracticeSessionRow session = repository.findSession(sessionId, userId)
                .orElseThrow(PracticeException::sessionNotFound);
        if (session.paperId() == null || session.skill() == null) {
            // Standalone question-set attempts live under /api/v1/practice.
            throw PracticeException.sessionNotFound();
        }
        return session;
    }

    private PaperSessionDataDto buildSessionData(
            PracticeSessionRow session,
            ExamPaperRow paper,
            List<PaperQuestionRow> questions,
            List<PracticeAnswerRow> answerRows
    ) {
        List<PaperPartRow> parts = repository.findParts(session.paperId(), session.skill());
        Map<UUID, List<PaperSessionQuestionDto>> questionsByPart = new LinkedHashMap<>();
        for (PaperPartRow part : parts) {
            questionsByPart.put(part.id(), new ArrayList<>());
        }
        Map<UUID, Integer> numbersByQuestion = new LinkedHashMap<>();
        for (PaperQuestionRow question : questions) {
            int number = questionNumber(question);
            numbersByQuestion.put(question.id(), number);
            List<PaperSessionQuestionDto> bucket = questionsByPart.get(question.questionSetId());
            if (bucket == null) {
                continue;
            }
            bucket.add(new PaperSessionQuestionDto(
                    question.id().toString(),
                    number,
                    question.seq(),
                    question.type().name(),
                    readContent(question)));
        }

        List<PaperPartDto> partDtos = new ArrayList<>(parts.size());
        for (PaperPartRow part : parts) {
            partDtos.add(new PaperPartDto(
                    part.id().toString(),
                    part.partLabel(),
                    part.partOrder(),
                    part.title(),
                    part.instructions(),
                    part.passageText(),
                    part.audioUrl(),
                    List.copyOf(questionsByPart.getOrDefault(part.id(), List.of()))));
        }

        List<PaperDraftAnswerDto> answerDtos = new ArrayList<>();
        for (PracticeAnswerRow answerRow : answerRows) {
            QuestionAnswer answer = readAnswerValue(answerRow.answerJson());
            if (answer == null || answer.isEmpty()) {
                continue;
            }
            Integer number = numbersByQuestion.get(answerRow.questionId());
            if (number == null) {
                continue;
            }
            answerDtos.add(new PaperDraftAnswerDto(
                    answerRow.questionId().toString(),
                    number,
                    answer.value(),
                    answer.values().isEmpty() ? null : answer.values()));
        }
        answerDtos.sort(Comparator.comparing(PaperDraftAnswerDto::number,
                Comparator.nullsLast(Comparator.naturalOrder())));

        return new PaperSessionDataDto(
                session.id().toString(),
                paper.id().toString(),
                paper.title(),
                session.skill(),
                session.status().name(),
                session.timeLimitSeconds(),
                formatUtc(session.startedAt()),
                partDtos,
                answerDtos);
    }

    private PaperResultDataDto buildResult(
            PracticeSessionRow session,
            List<PaperQuestionRow> questions,
            List<PracticeAnswerRow> answerRows
    ) {
        Map<UUID, PracticeAnswerRow> answersByQuestion = new LinkedHashMap<>();
        for (PracticeAnswerRow answerRow : answerRows) {
            answersByQuestion.put(answerRow.questionId(), answerRow);
        }

        Map<UUID, List<PaperResultQuestionDto>> resultsByPart = new LinkedHashMap<>();
        int gradableCount = 0;
        for (PaperQuestionRow question : questions) {
            boolean gradable = question.type().gradable();
            if (gradable) {
                gradableCount++;
            }
            PracticeAnswerRow answerRow = answersByQuestion.get(question.id());
            QuestionAnswer given = answerRow == null ? null : readAnswerValue(answerRow.answerJson());
            if (given != null && given.isEmpty()) {
                given = null;
            }
            QuestionAnswer expected = readAnswer(question);
            Boolean correct = gradable
                    ? Boolean.valueOf(answerRow != null && Boolean.TRUE.equals(answerRow.correct()))
                    : null;
            Object yourAnswer = answerPayload(given);
            Object correctAnswer = gradable ? answerPayload(expected) : null;
            resultsByPart.computeIfAbsent(question.questionSetId(), ignored -> new ArrayList<>())
                    .add(new PaperResultQuestionDto(
                            questionNumber(question),
                            question.type().name(),
                            correct,
                            gradable,
                            yourAnswer,
                            correctAnswer,
                            readExplanation(question)));
        }

        List<PaperPartRow> parts = repository.findParts(session.paperId(), session.skill());
        List<PaperResultPartDto> partDtos = new ArrayList<>(parts.size());
        for (PaperPartRow part : parts) {
            partDtos.add(new PaperResultPartDto(
                    part.partLabel(),
                    List.copyOf(resultsByPart.getOrDefault(part.id(), List.of()))));
        }

        int totalQuestions = session.totalQuestions();
        int correctCount = session.correctCount() == null ? 0 : session.correctCount();
        Integer scorePercent = gradableCount <= 0
                ? null
                : Integer.valueOf((int) Math.round(correctCount * 100.0 / gradableCount));
        PracticeSkill skill = parseStoredSkill(session.skill());
        Double estimatedBand = EstimatedBandTable.estimate(skill, correctCount, gradableCount);
        return new PaperResultDataDto(
                session.id().toString(),
                session.skill(),
                formatUtc(session.submittedAt()),
                session.elapsedSeconds(),
                totalQuestions,
                gradableCount,
                correctCount,
                scorePercent,
                estimatedBand,
                partDtos);
    }

    private Map<UUID, QuestionAnswer> validateInputs(List<PaperAnswerInput> inputs, List<PaperQuestionRow> questions) {
        Map<Integer, PaperQuestionRow> questionsByNumber = new LinkedHashMap<>();
        for (PaperQuestionRow question : questions) {
            questionsByNumber.put(questionNumber(question), question);
        }
        Map<UUID, QuestionAnswer> submitted = new LinkedHashMap<>();
        if (inputs == null) {
            return submitted;
        }
        for (PaperAnswerInput input : inputs) {
            if (input == null || input.questionNumber() == null) {
                throw AuthException.validation("answers.questionNumber", "Must not be null.");
            }
            PaperQuestionRow question = questionsByNumber.get(input.questionNumber());
            if (question == null) {
                throw AuthException.validation("answers.questionNumber",
                        "Must belong to this exam paper and skill.");
            }
            QuestionAnswer answer = toQuestionAnswer(input);
            if (submitted.put(question.id(), answer) != null) {
                throw AuthException.validation("answers.questionNumber", "Must appear only once.");
            }
        }
        return submitted;
    }

    private static QuestionAnswer toQuestionAnswer(PaperAnswerInput input) {
        boolean hasValue = input.value() != null && !input.value().isBlank();
        boolean hasValues = input.values() != null && !input.values().isEmpty();
        if (!hasValue && !hasValues) {
            throw AuthException.validation("answers.value", "Provide a non-empty value or values.");
        }
        if (hasValue && hasValues) {
            throw AuthException.validation("answers.value", "Provide either value or values, not both.");
        }
        if (hasValue) {
            String value = input.value().strip();
            if (value.length() > MAX_ANSWER_LENGTH) {
                throw AuthException.validation("answers.value", "Must be at most 5000 characters.");
            }
            return new QuestionAnswer(value, List.of());
        }
        List<String> values = new ArrayList<>(input.values().size());
        for (String raw : input.values()) {
            if (raw == null || raw.isBlank()) {
                throw AuthException.validation("answers.values", "Must contain only non-blank strings.");
            }
            String value = raw.strip();
            if (value.length() > MAX_ANSWER_LENGTH) {
                throw AuthException.validation("answers.values", "Each value must be at most 5000 characters.");
            }
            values.add(value);
        }
        return new QuestionAnswer(null, values);
    }

    private static int resolveElapsedSeconds(PracticeSessionRow session, Instant now) {
        long seconds = Duration.between(session.startedAt(), now).getSeconds();
        return (int) Math.clamp(seconds, 0L, 86_400L);
    }

    private QuestionContent readContent(PaperQuestionRow question) {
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

    private QuestionAnswer readAnswer(PaperQuestionRow question) {
        if (question.answerJson() == null || question.answerJson().isBlank()) {
            throw PracticeException.dataCorrupt();
        }
        try {
            QuestionAnswer answer = objectMapper.readValue(question.answerJson(), QuestionAnswer.class);
            return answer == null ? new QuestionAnswer(null, List.of()) : answer;
        } catch (JacksonException ex) {
            throw PracticeException.dataCorrupt();
        }
    }

    private QuestionAnswer readAnswerValue(String answerJson) {
        if (answerJson == null || answerJson.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(answerJson, QuestionAnswer.class);
        } catch (JacksonException ex) {
            return null;
        }
    }

    private String readExplanation(PaperQuestionRow question) {
        if (question.explanationJson() == null || question.explanationJson().isBlank()) {
            return null;
        }
        try {
            QuestionExplanation explanation =
                    objectMapper.readValue(question.explanationJson(), QuestionExplanation.class);
            return explanation == null ? null : explanation.text();
        } catch (JacksonException ex) {
            return null;
        }
    }

    private String writeAnswer(QuestionAnswer answer) {
        try {
            return objectMapper.writeValueAsString(answer);
        } catch (JacksonException ex) {
            throw PracticeException.dataCorrupt();
        }
    }

    /** Single-value answers serialize as a string, multi-value answers as a string list. */
    private static Object answerPayload(QuestionAnswer answer) {
        if (answer == null || answer.isEmpty()) {
            return null;
        }
        if (answer.value() != null && !answer.value().isBlank()) {
            return answer.value();
        }
        return answer.values();
    }

    private static int questionNumber(PaperQuestionRow question) {
        return question.number() == null ? question.seq() : question.number();
    }

    private static PracticeSkill parseStoredSkill(String raw) {
        try {
            return PracticeSkill.valueOf(raw);
        } catch (RuntimeException ex) {
            throw PracticeException.dataCorrupt();
        }
    }

    private static int effectiveDuration(PracticeSkill skill, Integer maxPartDuration) {
        if (maxPartDuration != null && maxPartDuration > 0) {
            return maxPartDuration;
        }
        return switch (skill) {
            case LISTENING -> DEFAULT_LISTENING_SECONDS;
            case READING -> DEFAULT_READING_SECONDS;
            case WRITING -> DEFAULT_WRITING_SECONDS;
            case SPEAKING -> DEFAULT_SPEAKING_SECONDS;
        };
    }

    private static PracticeSkill requireSkill(String raw) {
        if (raw == null || raw.isBlank()) {
            throw AuthException.validation("skill", "Must be LISTENING, READING, WRITING or SPEAKING.");
        }
        try {
            return PracticeSkill.valueOf(raw.strip());
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("skill", "Must be LISTENING, READING, WRITING or SPEAKING.");
        }
    }

    private UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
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

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }
}
