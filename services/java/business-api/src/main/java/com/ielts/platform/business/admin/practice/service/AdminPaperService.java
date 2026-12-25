package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.dto.PageMetaDto;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetLevel;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetWriteRow;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDetailDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperImportResultDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperListDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPackageDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartQuestionsAddedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperQuestionDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperSummaryDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperTypeCountDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionBody;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.BankQuestionSelectionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperPartRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperQuestionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperRequest;
import com.ielts.platform.business.admin.practice.dto.ExtractQuestionResultDto;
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
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.dto.PaperSkillSummaryDto;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    public static final String ACTION_PAPER_PART_DELETE = "ADMIN_PAPER_PART_DELETE";
    public static final String ACTION_PAPER_UPDATE = "ADMIN_PAPER_UPDATE";
    public static final String ACTION_PAPER_DELETE = "ADMIN_PAPER_DELETE";
    public static final String ACTION_PAPER_QUESTION_CREATE = "ADMIN_PAPER_QUESTION_CREATE";
    public static final String ACTION_PAPER_QUESTION_UPDATE = "ADMIN_PAPER_QUESTION_UPDATE";
    public static final String ACTION_PAPER_QUESTION_DELETE = "ADMIN_PAPER_QUESTION_DELETE";
    public static final String ACTION_PAPER_QUESTIONS_FROM_BANK = "ADMIN_PAPER_QUESTIONS_FROM_BANK";
    public static final String ACTION_PAPER_QUESTION_EXTRACT = "ADMIN_PAPER_QUESTION_EXTRACT";
    public static final String ACTION_PAPER_IMPORT = "ADMIN_PAPER_IMPORT";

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
    private static final int MAX_IMPORT_QUESTIONS = 500;
    private static final int FORMAT_VERSION = 1;
    private static final Set<String> PAPER_SOURCES =
            Set.of("CAMBRIDGE", "OFFICIAL", "MOCK", "CUSTOM");
    private static final int DEFAULT_LISTENING_SECONDS = 2400;
    private static final int DEFAULT_READING_SECONDS = 3600;
    private static final int DEFAULT_WRITING_SECONDS = 3600;
    private static final int DEFAULT_SPEAKING_SECONDS = 900;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final AdminPaperRepository repository;
    private final AuditLogRepository auditLogRepository;
    private final QuestionPayloadValidator payloadValidator;
    private final QuestionShapeValidator shapeValidator;
    private final QuestionPayloadCodec payloadCodec;

    public AdminPaperService(
            AdminPaperRepository repository,
            AuditLogRepository auditLogRepository,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.auditLogRepository = auditLogRepository;
        this.payloadValidator = new QuestionPayloadValidator(objectMapper);
        this.shapeValidator = new QuestionShapeValidator(objectMapper);
        this.payloadCodec = new QuestionPayloadCodec(objectMapper);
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

    // --- T58 paper question operations ---

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionCreatedDto addQuestion(
            String rawPaperId,
            String rawPartId,
            AdminQuestionBody body,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        UUID partId = requireUuid(rawPartId, "partId");
        repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        requirePart(paperId, partId);
        if (body == null) {
            throw AuthException.validation("request", "请求不能为空");
        }
        QuestionType type = parseQuestionType(body.type());
        QuestionShapeValidator.ValidatedQuestion validated =
                shapeValidator.validate(type, body.content(), body.answer(), body.explanation());
        List<PaperQuestionRow> existing = partQuestions(paperId, partId);
        int maxNumber = existing.stream()
                .mapToInt(AdminPaperService::questionNumber).max().orElse(0);
        int maxSeq = existing.stream().mapToInt(PaperQuestionRow::seq).max().orElse(0);
        int number;
        if (body.number() == null) {
            number = maxNumber + 1;
        } else {
            number = requirePositiveNumber(body.number());
            final int candidate = number;
            if (existing.stream().anyMatch(q -> questionNumber(q) == candidate)) {
                throw numberDuplicated();
            }
        }
        int seq = maxSeq + 1;
        UUID questionId = UUID.randomUUID();
        repository.createQuestion(partId, new PaperQuestionRow(
                questionId,
                partId,
                number,
                seq,
                validated.type(),
                validated.contentJson(),
                validated.answerJson(),
                validated.explanationJson()), Instant.now().truncatedTo(ChronoUnit.MILLIS));
        recordAudit(ACTION_PAPER_QUESTION_CREATE, actorUserId, clientIp,
                "paperId=" + paperId + ";partId=" + partId + ";questionId=" + questionId);
        return new AdminQuestionCreatedDto(
                questionId.toString(), number, seq, validated.type().name(),
                validated.content(), validated.answer(), validated.explanation());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionCreatedDto updateQuestion(
            String rawPaperId,
            String rawPartId,
            String rawQuestionId,
            AdminQuestionBody body,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        UUID partId = requireUuid(rawPartId, "partId");
        UUID questionId = requireUuid(rawQuestionId, "questionId");
        repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        requirePart(paperId, partId);
        if (body == null) {
            throw AuthException.validation("request", "请求不能为空");
        }
        List<PaperQuestionRow> questions = partQuestions(paperId, partId);
        PaperQuestionRow existing = questions.stream()
                .filter(question -> question.id().equals(questionId))
                .findFirst()
                .orElseThrow(AdminPaperService::questionNotFound);

        QuestionType type = body.type() == null || body.type().isBlank()
                ? existing.type()
                : parseQuestionType(body.type());
        QuestionContent content = body.content() != null
                ? body.content()
                : payloadCodec.readContent(existing.contentJson());
        QuestionAnswer answer = body.answer() != null
                ? body.answer()
                : payloadCodec.readAnswer(existing.answerJson());
        boolean explicitPayload = body.content() != null || body.answer() != null
                || body.type() != null || body.explanation() != null;
        QuestionExplanation explanation = explicitPayload
                ? body.explanation()
                : payloadCodec.readExplanation(existing.explanationJson());
        QuestionShapeValidator.ValidatedQuestion validated =
                shapeValidator.validate(type, content, answer, explanation);

        int currentNumber = questionNumber(existing);
        int number = currentNumber;
        if (body.number() != null) {
            number = requirePositiveNumber(body.number());
            if (number != currentNumber) {
                final int candidate = number;
                boolean duplicate = questions.stream()
                        .anyMatch(question -> !question.id().equals(questionId)
                                && questionNumber(question) == candidate);
                if (duplicate) {
                    throw numberDuplicated();
                }
            }
        }
        repository.updatePartQuestion(
                partId,
                questionId,
                number,
                existing.seq(),
                validated.type(),
                validated.contentJson(),
                validated.answerJson(),
                validated.explanationJson());
        recordAudit(ACTION_PAPER_QUESTION_UPDATE, actorUserId, clientIp,
                "paperId=" + paperId + ";partId=" + partId + ";questionId=" + questionId);
        return new AdminQuestionCreatedDto(
                questionId.toString(), number, existing.seq(), validated.type().name(),
                validated.content(), validated.answer(), validated.explanation());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionDeletedDto deleteQuestion(
            String rawPaperId,
            String rawPartId,
            String rawQuestionId,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        UUID partId = requireUuid(rawPartId, "partId");
        UUID questionId = requireUuid(rawQuestionId, "questionId");
        repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        requirePart(paperId, partId);
        List<PaperQuestionRow> questions = partQuestions(paperId, partId);
        questions.stream()
                .filter(question -> question.id().equals(questionId))
                .findFirst()
                .orElseThrow(AdminPaperService::questionNotFound);
        repository.deletePartQuestion(partId, questionId);
        List<PaperQuestionRow> remaining = questions.stream()
                .filter(question -> !question.id().equals(questionId))
                .sorted(Comparator.comparingInt((PaperQuestionRow q) -> questionNumber(q))
                        .thenComparingInt(PaperQuestionRow::seq))
                .toList();
        int index = 1;
        for (PaperQuestionRow question : remaining) {
            if (questionNumber(question) != index || question.seq() != index) {
                repository.updatePartQuestionPosition(partId, question.id(), index, index);
            }
            index++;
        }
        recordAudit(ACTION_PAPER_QUESTION_DELETE, actorUserId, clientIp,
                "paperId=" + paperId + ";partId=" + partId + ";questionId=" + questionId);
        return new AdminQuestionDeletedDto(true);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminPaperPartQuestionsAddedDto addQuestionsFromBank(
            String rawPaperId,
            String rawPartId,
            BankQuestionSelectionRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        UUID partId = requireUuid(rawPartId, "partId");
        repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        PaperPartRow part = requirePart(paperId, partId);
        if (request == null) {
            throw AuthException.validation("request", "请求不能为空");
        }
        List<String> rawIds = request.questionIds();
        if (rawIds == null || rawIds.isEmpty()) {
            throw AuthException.validation("questionIds", "请至少选择一道题目");
        }
        if (rawIds.size() > MAX_QUESTIONS_PER_PART) {
            throw AuthException.validation("questionIds", "一次最多选择 200 道题目");
        }
        UUID expectedSetId = request.questionSetId() == null || request.questionSetId().isBlank()
                ? null : requireUuid(request.questionSetId(), "questionSetId");
        List<UUID> questionIds = new ArrayList<>(rawIds.size());
        Set<UUID> seenIds = new HashSet<>();
        for (String rawId : rawIds) {
            UUID id = requireUuid(rawId, "questionIds");
            if (!seenIds.add(id)) {
                throw AuthException.validation("questionIds", "选择的题目不能重复");
            }
            questionIds.add(id);
        }
        List<PaperQuestionRow> sources = repository.findBankQuestions(questionIds);
        Map<UUID, PaperQuestionRow> sourcesById = new HashMap<>();
        for (PaperQuestionRow source : sources) {
            sourcesById.put(source.id(), source);
        }
        List<PaperQuestionRow> ordered = new ArrayList<>(questionIds.size());
        for (UUID id : questionIds) {
            PaperQuestionRow source = sourcesById.get(id);
            if (source == null) {
                throw AuthException.validation("questionIds", "选择的题目不存在或已被删除");
            }
            if (expectedSetId != null && !expectedSetId.equals(source.questionSetId())) {
                throw AuthException.validation("questionIds", "选择的题目不属于指定的题组");
            }
            ordered.add(source);
        }

        List<PaperQuestionRow> existing = partQuestions(paperId, partId);
        int maxNumber = existing.stream()
                .mapToInt(AdminPaperService::questionNumber).max().orElse(0);
        int maxSeq = existing.stream().mapToInt(PaperQuestionRow::seq).max().orElse(0);
        Set<String> usedGroupKeys = new HashSet<>();
        for (PaperQuestionRow question : existing) {
            QuestionContent content = payloadCodec.readContent(question.contentJson());
            if (content.groupKey() != null && !content.groupKey().isBlank()) {
                usedGroupKeys.add(content.groupKey());
            }
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        List<PaperQuestionRow> created = new ArrayList<>(ordered.size());
        int added = 0;
        for (PaperQuestionRow source : ordered) {
            added++;
            QuestionContent content = payloadCodec.readContent(source.contentJson());
            String groupKey = content.groupKey();
            if (groupKey != null && !groupKey.isBlank()) {
                String unique = groupKey;
                while (usedGroupKeys.contains(unique)) {
                    unique = unique + "-copy";
                }
                usedGroupKeys.add(unique);
                if (!unique.equals(groupKey)) {
                    content = withGroupKey(content, unique);
                }
            }
            PaperQuestionRow question = new PaperQuestionRow(
                    UUID.randomUUID(),
                    partId,
                    maxNumber + added,
                    maxSeq + added,
                    source.type(),
                    payloadCodec.writeContent(content),
                    source.answerJson(),
                    source.explanationJson());
            repository.createQuestion(partId, question, now);
            created.add(question);
        }
        recordAudit(ACTION_PAPER_QUESTIONS_FROM_BANK, actorUserId, clientIp,
                "paperId=" + paperId + ";partId=" + partId + ";added=" + added);
        List<PaperQuestionRow> updatedQuestions = new ArrayList<>(existing);
        updatedQuestions.addAll(created);
        return new AdminPaperPartQuestionsAddedDto(added, buildPartDto(part, updatedQuestions));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public ExtractQuestionResultDto extractQuestion(
            String rawPaperId,
            String rawPartId,
            String rawQuestionId,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        UUID partId = requireUuid(rawPartId, "partId");
        UUID questionId = requireUuid(rawQuestionId, "questionId");
        repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        PaperPartRow part = requirePart(paperId, partId);
        PaperQuestionRow target = partQuestions(paperId, partId).stream()
                .filter(question -> question.id().equals(questionId))
                .findFirst()
                .orElseThrow(AdminPaperService::questionNotFound);
        String baseTitle = part.title() == null ? "" : part.title();
        String rawTitle = baseTitle + " · 第 " + questionNumber(target) + " 题";
        String title = rawTitle.length() > MAX_TITLE_LENGTH
                ? rawTitle.substring(0, MAX_TITLE_LENGTH)
                : rawTitle;
        UUID newSetId = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        repository.createStandaloneQuestionSet(new AdminQuestionSetWriteRow(
                newSetId,
                title,
                part.skill(),
                part.level(),
                part.audioUrl(),
                part.instructions(),
                part.passageText(),
                part.durationSeconds(),
                null,
                null,
                now));
        repository.createQuestion(newSetId, new PaperQuestionRow(
                UUID.randomUUID(),
                newSetId,
                1,
                1,
                target.type(),
                target.contentJson(),
                target.answerJson(),
                target.explanationJson()), now);
        recordAudit(ACTION_PAPER_QUESTION_EXTRACT, actorUserId, clientIp,
                "paperId=" + paperId + ";partId=" + partId + ";questionId=" + questionId
                        + ";questionSetId=" + newSetId);
        return new ExtractQuestionResultDto(newSetId.toString(), title);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminPaperPartDeletedDto deletePart(
            String rawPaperId,
            String rawPartId,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        UUID partId = requireUuid(rawPartId, "partId");
        repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        List<PaperPartRow> parts = repository.findParts(paperId);
        PaperPartRow target = parts.stream()
                .filter(part -> part.id().equals(partId))
                .findFirst()
                .orElseThrow(AdminPaperService::partNotFound);
        int deleted = repository.deletePart(paperId, partId);
        if (deleted == 0) {
            throw partNotFound();
        }
        int offset = parts.stream()
                .filter(part -> part.skill() == target.skill())
                .mapToInt(PaperPartRow::partOrder)
                .max()
                .orElse(target.partOrder());
        repository.compactPartOrdersAfterDelete(
                paperId, target.skill().name(), target.partOrder(), Math.max(offset, 1));
        recordAudit(ACTION_PAPER_PART_DELETE, actorUserId, clientIp,
                "paperId=" + paperId + ";partId=" + partId);
        return new AdminPaperPartDeletedDto(partId.toString(), true);
    }

    // --- T58 paper package import / export ---

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminPaperImportResultDto importPaper(
            AdminPaperPackageDto packageDto,
            boolean dryRun,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        Map<String, Integer> bySkill = new LinkedHashMap<>();
        Map<String, Integer> byType = new LinkedHashMap<>();
        PreparedImport prepared = validatePackage(packageDto, errors, warnings, bySkill, byType);
        int totalParts = 0;
        int totalQuestions = 0;
        if (packageDto != null && packageDto.parts() != null) {
            totalParts = packageDto.parts().size();
            for (AdminPaperPackageDto.Part part : packageDto.parts()) {
                if (part != null && part.questions() != null) {
                    totalQuestions += part.questions().size();
                }
            }
        }
        AdminPaperImportResultDto.Summary summary =
                new AdminPaperImportResultDto.Summary(totalParts, totalQuestions, bySkill, byType);
        if (dryRun) {
            return AdminPaperImportResultDto.dryRun(errors.isEmpty(), errors, warnings, summary);
        }
        if (!errors.isEmpty() || prepared == null) {
            throw importInvalid();
        }
        UUID paperId = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        ExamPaperRow paperRow = new ExamPaperRow(
                paperId,
                prepared.title(),
                prepared.module(),
                PaperLicenseStatus.UNRATED,
                prepared.description(),
                prepared.sourceLabel(),
                now);
        repository.createPaper(paperRow);
        int questionCount = 0;
        for (ImportedPart part : prepared.parts()) {
            UUID partId = UUID.randomUUID();
            repository.createPart(
                    new PaperPartRow(
                            partId,
                            paperId,
                            PracticeSkill.valueOf(part.skill()),
                            part.partOrder(),
                            part.partLabel(),
                            part.title(),
                            part.level(),
                            part.instructions(),
                            part.passageText(),
                            part.audioUrl(),
                            part.durationSeconds()),
                    paperRow.licenseStatus().name(),
                    1,
                    now);
            int seq = 1;
            for (ImportedQuestion question : part.questions()) {
                repository.createQuestion(partId, new PaperQuestionRow(
                        UUID.randomUUID(),
                        partId,
                        question.number(),
                        seq,
                        question.type(),
                        question.contentJson(),
                        question.answerJson(),
                        question.explanationJson()), now);
                seq++;
                questionCount++;
            }
        }
        recordAudit(ACTION_PAPER_IMPORT, actorUserId, clientIp,
                "paperId=" + paperId + ";parts=" + prepared.parts().size()
                        + ";questions=" + questionCount);
        return AdminPaperImportResultDto.imported(
                paperId.toString(), prepared.parts().size(), questionCount);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminPaperPackageDto exportPaper(String rawPaperId, String clientIp) {
        requireAdmin();
        UUID paperId = requireUuid(rawPaperId, "paperId");
        ExamPaperRow paper = repository.findPaper(paperId).orElseThrow(AdminPaperService::paperNotFound);
        List<PaperPartRow> parts = repository.findParts(paperId);
        List<PaperQuestionRow> questions = repository.findQuestions(paperId);
        Map<UUID, List<PaperQuestionRow>> questionsByPart = new LinkedHashMap<>();
        for (PaperQuestionRow question : questions) {
            questionsByPart.computeIfAbsent(question.questionSetId(), ignored -> new ArrayList<>())
                    .add(question);
        }
        String source = "CUSTOM";
        String sourceRef = null;
        String label = trimToNull(paper.sourceLabel());
        if (label != null) {
            int separator = label.indexOf(" · ");
            if (separator > 0 && PAPER_SOURCES.contains(label.substring(0, separator))) {
                source = label.substring(0, separator);
                sourceRef = trimToNull(label.substring(separator + 3));
            } else if (PAPER_SOURCES.contains(label)) {
                source = label;
            } else {
                sourceRef = label;
            }
        }
        AdminPaperPackageDto.Paper paperDto = new AdminPaperPackageDto.Paper(
                paper.title(),
                paper.module().name(),
                source,
                sourceRef,
                null,
                paper.description());
        List<AdminPaperPackageDto.Part> partDtos = new ArrayList<>(parts.size());
        for (PaperPartRow part : parts) {
            List<PaperQuestionRow> partQuestions =
                    questionsByPart.getOrDefault(part.id(), List.of());
            List<AdminQuestionBody> questionDtos = new ArrayList<>(partQuestions.size());
            for (PaperQuestionRow question : partQuestions) {
                questionDtos.add(new AdminQuestionBody(
                        questionNumber(question),
                        question.type().name(),
                        payloadCodec.readContent(question.contentJson()),
                        payloadCodec.readAnswer(question.answerJson()),
                        payloadCodec.readExplanation(question.explanationJson())));
            }
            partDtos.add(new AdminPaperPackageDto.Part(
                    part.skill().name(),
                    part.partOrder(),
                    part.partLabel(),
                    part.title(),
                    part.level(),
                    part.instructions(),
                    part.passageText(),
                    part.audioUrl(),
                    part.durationSeconds(),
                    questionDtos));
        }
        return new AdminPaperPackageDto(FORMAT_VERSION, paperDto, partDtos);
    }

    // --- helpers ---

    private PreparedImport validatePackage(
            AdminPaperPackageDto packageDto,
            List<String> errors,
            List<String> warnings,
            Map<String, Integer> bySkill,
            Map<String, Integer> byType
    ) {
        if (packageDto == null) {
            errors.add("request: 试卷包内容不能为空");
            return null;
        }
        if (packageDto.formatVersion() == null || packageDto.formatVersion() != FORMAT_VERSION) {
            errors.add("formatVersion: 格式版本必须是 1");
        }
        String title = null;
        ExamModule module = null;
        String description = null;
        String sourceLabel = null;
        AdminPaperPackageDto.Paper rawPaper = packageDto.paper();
        if (rawPaper == null) {
            errors.add("paper: 试卷信息不能为空");
        } else {
            title = trimToNull(rawPaper.title());
            if (title == null) {
                errors.add("paper.title: 试卷标题不能为空");
            } else if (title.length() > MAX_TITLE_LENGTH) {
                errors.add("paper.title: 试卷标题不能超过 200 个字");
            }
            String moduleToken = trimToNull(rawPaper.module());
            if (moduleToken == null) {
                errors.add("paper.module: 考试类型只能是 ACADEMIC 或 GENERAL_TRAINING");
            } else {
                try {
                    module = ExamModule.valueOf(moduleToken);
                } catch (IllegalArgumentException ex) {
                    errors.add("paper.module: 考试类型只能是 ACADEMIC 或 GENERAL_TRAINING");
                }
            }
            String source = trimToNull(rawPaper.source());
            String sourceRef = trimToNull(rawPaper.sourceRef());
            if (source == null) {
                source = "CUSTOM";
            } else if (!PAPER_SOURCES.contains(source)) {
                errors.add("paper.source: 来源只能是 CAMBRIDGE、OFFICIAL、MOCK 或 CUSTOM");
                source = null;
            }
            if (sourceRef != null && sourceRef.length() > MAX_SOURCE_LABEL_LENGTH) {
                errors.add("paper.sourceRef: 来源编号不能超过 120 个字");
                sourceRef = null;
            }
            String difficulty = trimToNull(rawPaper.difficulty());
            if (difficulty != null && !"EASY".equals(difficulty)
                    && !"MEDIUM".equals(difficulty) && !"HARD".equals(difficulty)) {
                errors.add("paper.difficulty: 难度只能是 EASY、MEDIUM 或 HARD");
            }
            String rawDescription = trimToNull(rawPaper.description());
            if (rawDescription != null && rawDescription.length() > MAX_DESCRIPTION_LENGTH) {
                errors.add("paper.description: 试卷说明不能超过 500 个字");
            } else {
                description = rawDescription;
            }
            if (source != null) {
                sourceLabel = sourceRef == null ? source : source + " · " + sourceRef;
                if (sourceLabel.length() > MAX_SOURCE_LABEL_LENGTH) {
                    errors.add("paper.sourceRef: 来源编号不能超过 120 个字");
                    sourceLabel = null;
                }
            }
        }

        List<AdminPaperPackageDto.Part> rawParts = packageDto.parts();
        List<ImportedPart> preparedParts = new ArrayList<>();
        if (rawParts == null || rawParts.isEmpty()) {
            errors.add("parts: 试卷至少需要 1 个部分");
        } else {
            Set<String> partKeys = new HashSet<>();
            int totalQuestions = 0;
            for (int i = 0; i < rawParts.size(); i++) {
                AdminPaperPackageDto.Part rawPart = rawParts.get(i);
                String partPath = "parts[" + i + "]";
                if (rawPart == null) {
                    errors.add(partPath + ": 部分不能为空");
                    continue;
                }
                PracticeSkill skill = null;
                String rawSkill = trimToNull(rawPart.skill());
                if (rawSkill == null) {
                    errors.add(partPath + ".skill: 技能只能是 LISTENING、READING、WRITING 或 SPEAKING");
                } else {
                    try {
                        skill = PracticeSkill.valueOf(rawSkill);
                    } catch (IllegalArgumentException ex) {
                        errors.add(partPath
                                + ".skill: 技能只能是 LISTENING、READING、WRITING 或 SPEAKING");
                    }
                }
                int partOrder = 0;
                if (rawPart.partOrder() == null || rawPart.partOrder() < 1) {
                    errors.add(partPath + ".partOrder: 部分顺序必须是大于等于 1 的整数");
                } else {
                    partOrder = rawPart.partOrder();
                    if (skill != null && !partKeys.add(skill.name() + "#" + partOrder)) {
                        errors.add(partPath + ".partOrder: 同一技能下的部分顺序不能重复");
                    }
                }
                String partTitle = trimToNull(rawPart.title());
                if (partTitle == null) {
                    errors.add(partPath + ".title: 部分标题不能为空");
                } else if (partTitle.length() > MAX_TITLE_LENGTH) {
                    errors.add(partPath + ".title: 部分标题不能超过 200 个字");
                }
                String level = null;
                String rawLevel = trimToNull(rawPart.level());
                if (rawLevel == null) {
                    level = AdminQuestionSetLevel.B1.name();
                } else {
                    try {
                        level = AdminQuestionSetLevel.valueOf(rawLevel).name();
                    } catch (IllegalArgumentException ex) {
                        errors.add(partPath + ".level: 等级必须是 "
                                + AdminQuestionSetLevel.allowedValues() + " 之一");
                    }
                }
                String partLabel = trimToNull(rawPart.partLabel());
                if (partLabel != null && partLabel.length() > MAX_LABEL_LENGTH) {
                    errors.add(partPath + ".partLabel: 部分标签不能超过 32 个字");
                    partLabel = null;
                }
                String instructions = trimToNull(rawPart.instructions());
                if (instructions != null && instructions.length() > MAX_INSTRUCTIONS_LENGTH) {
                    errors.add(partPath + ".instructions: 部分说明不能超过 1000 个字");
                    instructions = null;
                }
                String passageText = optionalMultilineText(rawPart.passageText());
                if (passageText != null && passageText.length() > 20000) {
                    errors.add(partPath + ".passageText: 阅读原文不能超过 20000 个字");
                    passageText = null;
                }
                String audioUrl = trimToNull(rawPart.audioUrl());
                if (audioUrl != null && audioUrl.length() > MAX_AUDIO_URL_LENGTH) {
                    errors.add(partPath + ".audioUrl: 音频地址不能超过 512 个字");
                    audioUrl = null;
                }
                Integer durationSeconds = rawPart.durationSeconds();
                if (durationSeconds != null
                        && (durationSeconds < 0 || durationSeconds > MAX_DURATION_SECONDS)) {
                    errors.add(partPath + ".durationSeconds: 时长必须在 0 到 86400 秒之间");
                    durationSeconds = null;
                }

                List<AdminQuestionBody> rawQuestions = rawPart.questions();
                List<ImportedQuestion> preparedQuestions = new ArrayList<>();
                if (rawQuestions == null || rawQuestions.isEmpty()) {
                    errors.add(partPath + ".questions: 每个部分至少需要 1 道题");
                } else {
                    if (rawQuestions.size() > MAX_QUESTIONS_PER_PART) {
                        errors.add(partPath + ".questions: 每个部分最多 200 道题");
                    }
                    totalQuestions += rawQuestions.size();
                    Set<Integer> usedNumbers = new HashSet<>();
                    for (int j = 0; j < rawQuestions.size(); j++) {
                        AdminQuestionBody rawQuestion = rawQuestions.get(j);
                        if (rawQuestion == null) {
                            errors.add(partPath + ".questions[" + j + "]: 题目不能为空");
                            continue;
                        }
                        if (rawQuestion.number() != null) {
                            if (rawQuestion.number() < 1) {
                                errors.add(partPath + ".questions[" + j
                                        + "].number: 题号必须是大于等于 1 的整数");
                            } else if (!usedNumbers.add(rawQuestion.number())) {
                                errors.add(partPath + ".questions[" + j + "].number: 题号不能重复");
                            }
                        }
                    }
                    int nextAutoNumber = 1;
                    for (int j = 0; j < rawQuestions.size(); j++) {
                        AdminQuestionBody rawQuestion = rawQuestions.get(j);
                        if (rawQuestion == null) {
                            continue;
                        }
                        String questionPath = partPath + ".questions[" + j + "]";
                        int number;
                        if (rawQuestion.number() != null) {
                            number = rawQuestion.number() >= 1
                                    ? rawQuestion.number()
                                    : j + 1;
                        } else {
                            while (usedNumbers.contains(nextAutoNumber)) {
                                nextAutoNumber++;
                            }
                            number = nextAutoNumber;
                            usedNumbers.add(number);
                        }
                        QuestionType type = null;
                        String rawType = trimToNull(rawQuestion.type());
                        if (rawType == null) {
                            errors.add(questionPath + ".type: 题型不能为空");
                        } else {
                            try {
                                type = QuestionType.valueOf(rawType);
                            } catch (IllegalArgumentException ex) {
                                errors.add(questionPath + ".type: 题型不受支持");
                            }
                        }
                        if (type == null) {
                            continue;
                        }
                        byType.merge(type.name(), 1, Integer::sum);
                        List<String> questionErrors = shapeValidator.collectErrors(
                                type,
                                rawQuestion.content(),
                                rawQuestion.answer(),
                                rawQuestion.explanation(),
                                questionPath);
                        errors.addAll(questionErrors);
                        if (rawQuestion.explanation() == null
                                || trimToNull(rawQuestion.explanation().text()) == null) {
                            int labelOrder = partOrder > 0 ? partOrder : i + 1;
                            String partName = partLabel != null
                                    ? partLabel : "Part " + labelOrder;
                            warnings.add(partName + " 第 " + number + " 题没有解析");
                        }
                        if (questionErrors.isEmpty()) {
                            try {
                                QuestionShapeValidator.ValidatedQuestion validated =
                                        shapeValidator.validate(
                                                type,
                                                rawQuestion.content(),
                                                rawQuestion.answer(),
                                                rawQuestion.explanation());
                                preparedQuestions.add(new ImportedQuestion(
                                        number,
                                        validated.type(),
                                        validated.contentJson(),
                                        validated.answerJson(),
                                        validated.explanationJson()));
                            } catch (AuthException ex) {
                                String reason = ex.details().isEmpty()
                                        ? "题目内容格式不正确"
                                        : ex.details().get(0).reason();
                                errors.add(questionPath + ": " + reason);
                            }
                        }
                    }
                    if (skill != null) {
                        bySkill.merge(skill.name(), rawQuestions.size(), Integer::sum);
                    }
                }
                if (skill != null && partOrder > 0 && partTitle != null && level != null) {
                    preparedParts.add(new ImportedPart(
                            skill.name(),
                            partOrder,
                            partLabel,
                            partTitle,
                            level,
                            instructions,
                            passageText,
                            audioUrl,
                            durationSeconds,
                            preparedQuestions));
                }
            }
            if (totalQuestions > MAX_IMPORT_QUESTIONS) {
                errors.add("parts: 题目总数不能超过 500 道");
            }
        }
        if (title == null || module == null) {
            return null;
        }
        return new PreparedImport(title, module, description, sourceLabel, preparedParts);
    }

    private PaperPartRow requirePart(UUID paperId, UUID partId) {
        return repository.findParts(paperId).stream()
                .filter(part -> part.id().equals(partId))
                .findFirst()
                .orElseThrow(AdminPaperService::partNotFound);
    }

    private List<PaperQuestionRow> partQuestions(UUID paperId, UUID partId) {
        return repository.findQuestions(paperId).stream()
                .filter(question -> partId.equals(question.questionSetId()))
                .sorted(Comparator.comparingInt((PaperQuestionRow q) -> questionNumber(q))
                        .thenComparingInt(PaperQuestionRow::seq))
                .toList();
    }

    private static int questionNumber(PaperQuestionRow question) {
        return question.number() != null ? question.number() : question.seq();
    }

    private static AdminPaperPartDto buildPartDto(
            PaperPartRow part,
            List<PaperQuestionRow> partQuestions
    ) {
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
        return new AdminPaperPartDto(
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
                questionDtos);
    }

    private static QuestionContent withGroupKey(QuestionContent content, String groupKey) {
        return new QuestionContent(
                content.prompt(),
                content.options(),
                content.minWords(),
                content.part(),
                content.bulletPoints(),
                content.number(),
                groupKey,
                content.groupTitle(),
                content.groupInstructions(),
                content.sharedText(),
                content.imageUrl(),
                content.pool(),
                content.blankCount());
    }

    private static QuestionType parseQuestionType(String rawType) {
        String value = trimToNull(rawType);
        if (value == null) {
            throw AuthException.validation("type", "题型不能为空");
        }
        try {
            return QuestionType.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("type", "题型不受支持");
        }
    }

    private static int requirePositiveNumber(Integer rawNumber) {
        if (rawNumber == null || rawNumber < 1) {
            throw AuthException.validation("number", "题号必须是大于等于 1 的整数");
        }
        return rawNumber;
    }

    private static AdminException partNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                AdminPracticeErrorCodes.PAPER_PART_NOT_FOUND,
                AdminPracticeErrorCodes.MESSAGE_PAPER_PART_NOT_FOUND);
    }

    private static AdminException questionNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                AdminPracticeErrorCodes.QUESTION_NOT_FOUND,
                AdminPracticeErrorCodes.MESSAGE_QUESTION_NOT_FOUND);
    }

    private static AdminException numberDuplicated() {
        return AdminException.of(HttpStatus.BAD_REQUEST,
                AdminPracticeErrorCodes.PAPER_QUESTION_NUMBER_DUPLICATED,
                AdminPracticeErrorCodes.MESSAGE_PAPER_QUESTION_NUMBER_DUPLICATED);
    }

    private static AdminException importInvalid() {
        return AdminException.of(HttpStatus.BAD_REQUEST,
                AdminPracticeErrorCodes.PAPER_IMPORT_INVALID,
                AdminPracticeErrorCodes.MESSAGE_PAPER_IMPORT_INVALID);
    }

    private record ImportedQuestion(
            int number,
            QuestionType type,
            String contentJson,
            String answerJson,
            String explanationJson
    ) {
    }

    private record ImportedPart(
            String skill,
            int partOrder,
            String partLabel,
            String title,
            String level,
            String instructions,
            String passageText,
            String audioUrl,
            Integer durationSeconds,
            List<ImportedQuestion> questions
    ) {
    }

    private record PreparedImport(
            String title,
            ExamModule module,
            String description,
            String sourceLabel,
            List<ImportedPart> parts
    ) {
    }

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
            partDtos.add(buildPartDto(part, questionsByPart.getOrDefault(part.id(), List.of())));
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
