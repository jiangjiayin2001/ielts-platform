package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.dto.PageMetaDto;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetLevel;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDetailDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperListDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperQuestionDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperSummaryDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperTypeCountDto;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperPartRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperQuestionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperRequest;
import com.ielts.platform.business.admin.practice.dto.PatchAdminPaperRequest;
import com.ielts.platform.business.admin.practice.repository.AdminPaperRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.domain.ExamModule;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperLicenseStatus;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.dto.PaperSkillSummaryDto;
import org.slf4j.MDC;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Administrator exam-paper management (T30): list, create, detail, add part (batch of numbered
 * questions), patch classification fields and delete.
 *
 * <p>Security invariants: every method requires {@code ROLE_ADMIN} both via HTTP rules and
 * {@code @PreAuthorize} + {@link CurrentUser#requireAdmin()}; JSON payloads are validated by
 * {@link QuestionPayloadValidator} before any write; every write records an audit row inside the
 * business transaction; deleting a paper with any learner attempt is refused with 409 instead of
 * silently destroying data.
 */
@Service
public class AdminPaperService {

    public static final String ACTION_PAPER_CREATE = "ADMIN_PAPER_CREATE";
    public static final String ACTION_PAPER_PART_CREATE = "ADMIN_PAPER_PART_CREATE";
    public static final String ACTION_PAPER_UPDATE = "ADMIN_PAPER_UPDATE";
    public static final String ACTION_PAPER_DELETE = "ADMIN_PAPER_DELETE";

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_DESCRIPTION_LENGTH = 500;
    private static final int MAX_SOURCE_LABEL_LENGTH = 120;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MAX_LABEL_LENGTH = 32;
    private static final int MAX_INSTRUCTIONS_LENGTH = 1000;
    private static final int MAX_AUDIO_URL_LENGTH = 512;
    private static final int MAX_ID_LENGTH = 36;
    private static final int MAX_TRACE_ID_LENGTH = 32;
    private static final int MAX_QUESTIONS_PER_PART = 200;
    private static final int MAX_DURATION_SECONDS = 86_400;
    private static final int DEFAULT_LISTENING_SECONDS = 2400;
    private static final int DEFAULT_READING_SECONDS = 3600;
    private static final int DEFAULT_WRITING_SECONDS = 3600;
    private static final int DEFAULT_SPEAKING_SECONDS = 900;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final AdminPaperRepository repository;
    private final AuditLogRepository auditLogRepository;
    private final QuestionPayloadValidator payloadValidator;

    public AdminPaperService(
            AdminPaperRepository repository,
            AuditLogRepository auditLogRepository,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.auditLogRepository = auditLogRepository;
        this.payloadValidator = new QuestionPayloadValidator(objectMapper);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public AdminPaperListDataDto listPapers(
            Integer pageParam,
            Integer sizeParam,
            String rawModule,
            String rawSkill,
            String rawKeyword,
            String rawSource,
            String clientIp
    ) {
        requireAdmin();
        int page = normalizePage(pageParam);
        int size = normalizeSize(sizeParam);
        ExamModule module = optionalModule(rawModule);
        PracticeSkill skill = optionalSkill(rawSkill);
        String keyword = normalizeKeyword(rawKeyword);
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);
        String source = normalizeSourceFilter(rawSource);
        String sourcePattern = source == null ? null : LikePattern.containsPattern(source);
        String moduleName = module == null ? null : module.name();
        String skillName = skill == null ? null : skill.name();

        long totalElements = repository.countPapers(pattern, moduleName, skillName, sourcePattern);
        long offset = (long) page * size;
        List<ExamPaperRow> papers = totalElements == 0 || offset >= totalElements
                ? List.of()
                : repository.findPapers(pattern, moduleName, skillName, sourcePattern, size, offset);
        List<UUID> paperIds = papers.stream().map(ExamPaperRow::id).toList();
        Map<UUID, List<PaperSkillSummaryRow>> summariesByPaper = groupSkillSummaries(
                repository.findSkillSummaries(paperIds));

        List<AdminPaperSummaryDto> items = new ArrayList<>(papers.size());
        for (ExamPaperRow paper : papers) {
            List<PaperSkillSummaryDto> skills = toSkillDtos(
                    summariesByPaper.getOrDefault(paper.id(), List.of()));
            int questionCount = skills.stream().mapToInt(PaperSkillSummaryDto::questionCount).sum();
            items.add(new AdminPaperSummaryDto(
                    paper.id().toString(),
                    paper.title(),
                    paper.module().name(),
                    paper.licenseStatus().name(),
                    paper.description(),
                    paper.sourceLabel(),
                    formatUtc(paper.createdAt()),
                    skills,
                    questionCount));
        }
        return new AdminPaperListDataDto(
                items,
                new PageMetaDto(page, size, totalElements, totalPages(totalElements, size)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminPaperDataDto createPaper(CreateAdminPaperRequest request, String clientIp) {
        UUID actorUserId = requireAdmin();
        String title = requireTitle(request == null ? null : request.title());
        ExamModule module = requireModule(request == null ? null : request.module());
        PaperLicenseStatus licenseStatus = normalizeLicenseStatus(request == null ? null : request.licenseStatus());
        String description = normalizeDescription(request == null ? null : request.description());
        String sourceLabel = normalizeSourceLabel(request == null ? null : request.sourceLabel());
        ExamPaperRow row = new ExamPaperRow(
                UUID.randomUUID(),
                title,
                module,
                licenseStatus,
                description,
                sourceLabel,
                Instant.now().truncatedTo(ChronoUnit.MILLIS));
        repository.createPaper(row);
        recordAudit(ACTION_PAPER_CREATE, actorUserId, clientIp, "paperId=" + row.id());
        return new AdminPaperDataDto(toDetail(row, List.of(), List.of(), List.of()));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminPaperDataDto getPaper(String rawPaperId, String clientIp) {
        requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        ExamPaperRow paper = repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        return new AdminPaperDataDto(buildDetail(paper));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminPaperPartCreatedDto addPart(
            String rawPaperId,
            CreateAdminPaperPartRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        ExamPaperRow paper = repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        PracticeSkill skill = requireSkill(request == null ? null : request.skill());
        int partOrder = requirePartOrder(request == null ? null : request.partOrder());
        String title = requireTitle(request == null ? null : request.title());
        String level = requireLevel(request == null ? null : request.level());
        String partLabel = optionalText(request == null ? null : request.partLabel(),
                "partLabel", MAX_LABEL_LENGTH);
        String instructions = optionalText(request == null ? null : request.instructions(),
                "instructions", MAX_INSTRUCTIONS_LENGTH);
        String passageText = optionalMultilineText(request == null ? null : request.passageText());
        String audioUrl = optionalText(request == null ? null : request.audioUrl(),
                "audioUrl", MAX_AUDIO_URL_LENGTH);
        Integer durationSeconds = normalizeDuration(request == null ? null : request.durationSeconds());

        List<CreateAdminPaperQuestionRequest> rawQuestions = request == null ? null : request.questions();
        if (rawQuestions == null || rawQuestions.isEmpty() || rawQuestions.size() > MAX_QUESTIONS_PER_PART) {
            throw AuthException.validation("questions", "Must contain between 1 and 200 questions.");
        }
        List<PreparedQuestion> prepared = new ArrayList<>(rawQuestions.size());
        Set<Integer> seenNumbers = new HashSet<>();
        for (CreateAdminPaperQuestionRequest raw : rawQuestions) {
            if (raw == null) {
                throw AuthException.validation("questions", "Must not contain null.");
            }
            Integer number = raw.number();
            if (number == null || number < 1) {
                throw AuthException.validation("questions.number", "Must be an integer >= 1.");
            }
            if (!seenNumbers.add(number)) {
                throw AuthException.validation("questions.number", "Must not contain duplicates.");
            }
            QuestionType type = requireQuestionType(raw.type());
            String contentJson = requireJsonText(raw.content(), "questions.content");
            String answerJson = requireJsonText(raw.answer(), "questions.answer");
            String explanationJson = trimToNull(raw.explanation());
            payloadValidator.validate(type, contentJson, answerJson, explanationJson);
            prepared.add(new PreparedQuestion(
                    number, type, contentJson, answerJson, explanationJson));
        }
        prepared.sort(Comparator.comparingInt(PreparedQuestion::number));
        for (int index = 1; index < prepared.size(); index++) {
            if (prepared.get(index).number() != prepared.get(index - 1).number() + 1) {
                throw AuthException.validation("questions.number", "Question numbers must be consecutive.");
            }
        }
        if (repository.countPartsByOrder(paperId, skill.name(), partOrder) > 0) {
            throw partConflict();
        }
        List<Integer> existingNumbers = repository.findExistingQuestionNumbers(paperId, skill.name());
        for (PreparedQuestion question : prepared) {
            if (existingNumbers.contains(question.number())) {
                throw partConflict();
            }
        }

        UUID partId = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        PaperPartRow part = new PaperPartRow(
                partId,
                paperId,
                skill,
                partOrder,
                partLabel,
                title,
                level,
                instructions,
                passageText,
                audioUrl,
                durationSeconds);
        try {
            repository.createPart(part, paper.licenseStatus().name(), 1, now);
            int seq = 1;
            for (PreparedQuestion question : prepared) {
                repository.createQuestion(
                        partId,
                        new PaperQuestionRow(
                                UUID.randomUUID(),
                                partId,
                                question.number(),
                                seq,
                                question.type(),
                                question.contentJson(),
                                question.answerJson(),
                                question.explanationJson()),
                        now);
                seq++;
            }
        } catch (DuplicateKeyException ex) {
            // Defensive translation: uk_question_sets_paper_skill_part / uk_questions_set_seq /
            // uk_questions_set_number races must surface as 409, never 500, with no success audit.
            throw partConflict();
        }
        recordAudit(ACTION_PAPER_PART_CREATE, actorUserId, clientIp,
                "paperId=" + paperId + ";partId=" + partId);
        return new AdminPaperPartCreatedDto(partId.toString(), prepared.size());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminPaperDataDto patchPaper(
            String rawPaperId,
            PatchAdminPaperRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        ExamPaperRow current = repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        String title = request != null && request.title() != null
                ? requireTitle(request.title())
                : current.title();
        ExamModule module = request != null && request.module() != null
                ? requireModule(request.module())
                : current.module();
        PaperLicenseStatus licenseStatus = request != null && request.licenseStatus() != null
                ? normalizeLicenseStatus(request.licenseStatus())
                : current.licenseStatus();
        String description = request != null && request.description() != null
                ? normalizeDescription(request.description())
                : current.description();
        String sourceLabel = request != null && request.sourceLabel() != null
                ? normalizeSourceLabel(request.sourceLabel())
                : current.sourceLabel();
        ExamPaperRow updated = new ExamPaperRow(
                paperId, title, module, licenseStatus, description, sourceLabel, current.createdAt());
        repository.updatePaper(updated);
        recordAudit(ACTION_PAPER_UPDATE, actorUserId, clientIp, "paperId=" + paperId);
        return new AdminPaperDataDto(buildDetail(updated));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminPaperDeletedDto deletePaper(String rawPaperId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        if (repository.countSessionsByPaperId(paperId) > 0) {
            throw AdminException.of(
                    HttpStatus.CONFLICT,
                    AdminPracticeErrorCodes.PAPER_HAS_SESSIONS,
                    AdminPracticeErrorCodes.MESSAGE_PAPER_HAS_SESSIONS);
        }
        int deleted = repository.deletePaper(paperId);
        if (deleted == 0) {
            throw paperNotFound();
        }
        recordAudit(ACTION_PAPER_DELETE, actorUserId, clientIp, "paperId=" + paperId);
        return new AdminPaperDeletedDto(paperId.toString());
    }

    // --- helpers ---

    private AdminPaperDetailDto buildDetail(ExamPaperRow paper) {
        List<PaperSkillSummaryRow> summaries = repository.findSkillSummaries(List.of(paper.id()));
        return toDetail(paper, summaries, repository.findParts(paper.id()), repository.findQuestions(paper.id()));
    }

    private static AdminPaperDetailDto toDetail(
            ExamPaperRow paper,
            List<PaperSkillSummaryRow> summaries,
            List<PaperPartRow> parts,
            List<PaperQuestionRow> questions
    ) {
        Map<UUID, List<PaperQuestionRow>> questionsByPart = new LinkedHashMap<>();
        for (PaperQuestionRow question : questions) {
            questionsByPart.computeIfAbsent(question.questionSetId(), ignored -> new ArrayList<>())
                    .add(question);
        }
        List<AdminPaperPartDto> partDtos = new ArrayList<>(parts.size());
        for (PaperPartRow part : parts) {
            List<PaperQuestionRow> partQuestions = questionsByPart.getOrDefault(part.id(), List.of());
            Map<String, Integer> counts = new LinkedHashMap<>();
            List<AdminPaperQuestionDto> questionDtos = new ArrayList<>(partQuestions.size());
            for (PaperQuestionRow question : partQuestions) {
                counts.merge(question.type().name(), 1, Integer::sum);
                questionDtos.add(new AdminPaperQuestionDto(
                        question.id().toString(),
                        question.number(),
                        question.seq(),
                        question.type().name(),
                        question.contentJson(),
                        question.answerJson(),
                        question.explanationJson()));
            }
            List<AdminPaperTypeCountDto> distribution = counts.entrySet().stream()
                    .map(entry -> new AdminPaperTypeCountDto(entry.getKey(), entry.getValue()))
                    .toList();
            partDtos.add(new AdminPaperPartDto(
                    part.id().toString(),
                    part.skill().name(),
                    part.partOrder(),
                    part.partLabel(),
                    part.title(),
                    part.level(),
                    part.instructions(),
                    part.passageText(),
                    part.audioUrl(),
                    part.durationSeconds(),
                    questionDtos.size(),
                    distribution,
                    questionDtos));
        }
        return new AdminPaperDetailDto(
                paper.id().toString(),
                paper.title(),
                paper.module().name(),
                paper.licenseStatus().name(),
                paper.description(),
                paper.sourceLabel(),
                formatUtc(paper.createdAt()),
                questions.size(),
                toSkillDtos(summaries),
                partDtos);
    }

    private static Map<UUID, List<PaperSkillSummaryRow>> groupSkillSummaries(List<PaperSkillSummaryRow> summaries) {
        Map<UUID, List<PaperSkillSummaryRow>> grouped = new LinkedHashMap<>();
        for (PaperSkillSummaryRow summary : summaries) {
            grouped.computeIfAbsent(summary.paperId(), ignored -> new ArrayList<>()).add(summary);
        }
        return grouped;
    }

    private static List<PaperSkillSummaryDto> toSkillDtos(List<PaperSkillSummaryRow> summaries) {
        return summaries.stream()
                .sorted(Comparator.comparingInt(summary -> summary.skill().ordinal()))
                .map(summary -> new PaperSkillSummaryDto(
                        summary.skill().name(),
                        summary.questionCount(),
                        summary.partCount(),
                        effectiveDuration(summary.skill(), summary.durationSeconds())))
                .toList();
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

    private void recordAudit(String action, UUID actorUserId, String clientIp, String note) {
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
                note,
                Instant.now()));
    }

    private static AdminException paperNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                AdminPracticeErrorCodes.PAPER_NOT_FOUND,
                AdminPracticeErrorCodes.MESSAGE_PAPER_NOT_FOUND);
    }

    private static AdminException partConflict() {
        return AdminException.of(HttpStatus.CONFLICT,
                AdminPracticeErrorCodes.PAPER_PART_CONFLICT,
                AdminPracticeErrorCodes.MESSAGE_PAPER_PART_CONFLICT);
    }

    private static int normalizePage(Integer rawPage) {
        if (rawPage == null) {
            return 0;
        }
        if (rawPage < 0) {
            throw AuthException.validation("page", "Must be at least 0.");
        }
        return rawPage;
    }

    private static int normalizeSize(Integer rawSize) {
        if (rawSize == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (rawSize < 1) {
            throw AuthException.validation("size", "Must be at least 1.");
        }
        return Math.min(rawSize, MAX_PAGE_SIZE);
    }

    private static int totalPages(long totalElements, int size) {
        return totalElements == 0 ? 0 : (int) ((totalElements + size - 1) / size);
    }

    private static String normalizeKeyword(String raw) {
        String keyword = trimToNull(raw);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw AuthException.validation("q", "Must be at most 100 characters.");
        }
        return keyword;
    }

    private static ExamModule optionalModule(String raw) {
        String value = trimToNull(raw);
        return value == null ? null : requireModule(value);
    }

    private static ExamModule requireModule(String raw) {
        String value = trimToNull(raw);
        if (value != null) {
            try {
                return ExamModule.valueOf(value);
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("module", "Must be ACADEMIC or GENERAL_TRAINING.");
    }

    private static PracticeSkill optionalSkill(String raw) {
        String value = trimToNull(raw);
        return value == null ? null : requireSkill(value);
    }

    private static PracticeSkill requireSkill(String raw) {
        String value = trimToNull(raw);
        if (value != null) {
            try {
                return PracticeSkill.valueOf(value);
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("skill", "Must be LISTENING, READING, WRITING or SPEAKING.");
    }

    private static PaperLicenseStatus normalizeLicenseStatus(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return PaperLicenseStatus.UNRATED;
        }
        try {
            return PaperLicenseStatus.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("licenseStatus", "Must be LICENSED, INTERNAL or UNRATED.");
        }
    }

    private static String requireTitle(String raw) {
        String title = trimToNull(raw);
        if (title == null) {
            throw AuthException.validation("title", "Must not be blank.");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw AuthException.validation("title", "Must be at most 200 characters.");
        }
        return title;
    }

    private static String normalizeDescription(String raw) {
        String description = trimToNull(raw);
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw AuthException.validation("description", "Must be at most 500 characters.");
        }
        return description;
    }

    /**
     * Source label is free text filled by an administrator (provenance of the paper); it is
     * never validated against a fixed vocabulary and blank clears it.
     */
    private static String normalizeSourceLabel(String raw) {
        return optionalText(raw, "sourceLabel", MAX_SOURCE_LABEL_LENGTH);
    }

    private static String normalizeSourceFilter(String raw) {
        String source = trimToNull(raw);
        if (source != null && source.length() > MAX_SOURCE_LABEL_LENGTH) {
            throw AuthException.validation("source", "Must be at most 120 characters.");
        }
        return source;
    }

    private static int requirePartOrder(Integer raw) {
        if (raw == null || raw < 1) {
            throw AuthException.validation("partOrder", "Must be an integer >= 1.");
        }
        return raw;
    }

    private static String requireLevel(String raw) {
        String value = trimToNull(raw);
        if (value != null) {
            try {
                return AdminQuestionSetLevel.valueOf(value).name();
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("level", "Must be one of " + AdminQuestionSetLevel.allowedValues() + ".");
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
        return stripped.isEmpty() ? null : stripped;
    }

    private static Integer normalizeDuration(Integer raw) {
        if (raw == null) {
            return null;
        }
        if (raw < 0 || raw > MAX_DURATION_SECONDS) {
            throw AuthException.validation("durationSeconds", "Must be between 0 and 86400.");
        }
        return raw;
    }

    private static QuestionType requireQuestionType(String raw) {
        String value = trimToNull(raw);
        if (value != null) {
            try {
                return QuestionType.valueOf(value);
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("questions.type",
                "Must be one of SINGLE_CHOICE, MULTIPLE_ANSWER, TRUE_FALSE_NOT_GIVEN, YES_NO_NOT_GIVEN, "
                        + "MATCHING, COMPLETION, SHORT_ANSWER, ESSAY or SPEAKING_PROMPT.");
    }

    private static String requireJsonText(String raw, String field) {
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

    private record PreparedQuestion(
            int number,
            QuestionType type,
            String contentJson,
            String answerJson,
            String explanationJson
    ) {
    }
}
