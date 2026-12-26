package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetLevel;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetWriteRow;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionBody;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionListDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetItemDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetLibraryDetailDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetPagedDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetQuestionBriefDto;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionSetWithQuestionsRequest;
import com.ielts.platform.business.admin.practice.dto.PatchAdminQuestionSetRequest;
import com.ielts.platform.business.admin.practice.repository.AdminQuestionSetRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.domain.QuestionTypeLabels;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Administrator question-set library ({@code /api/v1/admin/question-sets}): paged list, detail,
 * metadata edit and standalone-set deletion (T42 / T45).
 *
 * <p>Security invariants: every method requires {@code ROLE_ADMIN} both via the HTTP rule
 * ({@code SecurityPaths.ADMIN_PREFIX}) and {@code @PreAuthorize} + {@link CurrentUser#requireAdmin()};
 * the keyword LIKE pattern is escaped by {@link LikePattern} and bound as a parameter; audit rows
 * are written inside the transaction and contain only the question set id and the names of the
 * changed fields (never the values).
 */
@Service
public class AdminQuestionSetService {

    public static final String ACTION_QUESTION_SET_UPDATE = "ADMIN_QUESTION_SET_UPDATE";
    public static final String ACTION_QUESTION_SET_DELETE = "ADMIN_QUESTION_SET_DELETE";
    public static final String ACTION_QUESTION_SET_CREATE = "ADMIN_QUESTION_SET_CREATE";
    public static final String ACTION_QUESTION_CREATE = "ADMIN_QUESTION_CREATE";
    public static final String ACTION_QUESTION_UPDATE = "ADMIN_QUESTION_UPDATE";
    public static final String ACTION_QUESTION_DELETE = "ADMIN_QUESTION_DELETE";

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MIN_TITLE_LENGTH = 1;
    private static final int MAX_TITLE_LENGTH = 100;
    private static final int MAX_SCENE_LENGTH = 32;
    private static final int MIN_SORT_ORDER = 0;
    private static final int MAX_SORT_ORDER = 9999;
    private static final int MAX_TRACE_ID_LENGTH = 32;
    private static final int MAX_ID_LENGTH = 36;
    private static final int MAX_PART_LABEL_LENGTH = 32;
    private static final int MAX_INSTRUCTIONS_LENGTH = 1000;
    private static final int MAX_PASSAGE_TEXT_LENGTH = 20000;
    private static final int MAX_SOURCE_LABEL_LENGTH = 64;
    private static final int MAX_AUDIO_URL_LENGTH = 512;
    private static final int MAX_CREATE_TITLE_LENGTH = 200;
    private static final int MAX_DURATION_SECONDS = 86_400;
    private static final int MAX_QUESTIONS_PER_SET = 200;
    private static final int MAX_INSTRUCTIONS_PREVIEW_LENGTH = 80;
    private static final int MAX_PROMPT_PREVIEW_LENGTH = 60;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final AdminQuestionSetRepository repository;
    private final AuditLogRepository auditLogRepository;
    private final QuestionSetCache questionSetCache;
    private final QuestionPayloadCodec payloadCodec;
    private final QuestionShapeValidator shapeValidator;

    public AdminQuestionSetService(
            AdminQuestionSetRepository repository,
            AuditLogRepository auditLogRepository,
            QuestionSetCache questionSetCache
    ) {
        this(repository, auditLogRepository, questionSetCache, new ObjectMapper());
    }

    @Autowired
    public AdminQuestionSetService(
            AdminQuestionSetRepository repository,
            AuditLogRepository auditLogRepository,
            QuestionSetCache questionSetCache,
            ObjectMapper objectMapper
    ) {
        this.repository = repository;
        this.auditLogRepository = auditLogRepository;
        this.questionSetCache = questionSetCache;
        this.payloadCodec = new QuestionPayloadCodec(objectMapper);
        this.shapeValidator = new QuestionShapeValidator(objectMapper);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public AdminQuestionSetPagedDataDto listQuestionSets(
            Integer rawLimit,
            Integer rawPage,
            String rawSkill,
            String rawPaperId,
            String rawKeyword,
            Boolean published
    ) {
        requireAdmin();
        int page = normalizePage(rawPage);
        int limit = normalizeLimit(rawLimit);
        PracticeSkill skill = optionalSkill(rawSkill);
        UUID paperId = optionalUuid(rawPaperId, "paperId");
        String keyword = normalizeKeyword(rawKeyword);
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);
        String skillName = skill == null ? null : skill.name();

        long total = repository.countQuestionSets(skillName, paperId, pattern, published);
        long offsetLong = (long) (page - 1) * limit;
        List<AdminQuestionSetListRow> rows = offsetLong > Integer.MAX_VALUE
                ? List.of()
                : repository.findQuestionSets(skillName, paperId, pattern, published, limit, (int) offsetLong);
        List<AdminQuestionSetItemDto> items = rows.stream()
                .map(AdminQuestionSetService::toItem)
                .toList();
        return new AdminQuestionSetPagedDataDto(items, page, limit, total);
    }

    /** Read-only metadata + question briefs used to prefill the edit dialog (T45). */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminQuestionSetLibraryDetailDto getQuestionSetDetail(
            String rawQuestionSetId,
            String clientIp
    ) {
        requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        AdminQuestionSetListRow row = repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        List<AdminQuestionSetQuestionBriefDto> questions = repository.findQuestionBriefs(questionSetId)
                .stream()
                .map(brief -> new AdminQuestionSetQuestionBriefDto(
                        brief.number(),
                        brief.type().name(),
                        QuestionTypeLabels.labelOf(brief.type()),
                        truncate(brief.promptExcerpt(), MAX_PROMPT_PREVIEW_LENGTH)))
                .toList();
        return new AdminQuestionSetLibraryDetailDto(
                row.id().toString(),
                row.title(),
                row.skill().name(),
                row.level(),
                row.partLabel(),
                row.instructions(),
                row.passageText(),
                row.audioUrl(),
                row.scene(),
                row.difficulty(),
                row.published(),
                row.sortOrder(),
                row.selfSourceLabel(),
                row.paperTitle(),
                row.questionCount(),
                formatUtc(row.updatedAt()),
                questions);
    }

    /** T84: full question list with structured content/answer, used to prefill the admin editor. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminQuestionListDataDto listQuestions(String rawQuestionSetId) {
        requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        List<AdminQuestionCreatedDto> items = repository.findQuestions(questionSetId).stream()
                .map(row -> toCreatedQuestion(row, row.seq()))
                .toList();
        return new AdminQuestionListDataDto(items);
    }

    /** T84: read one full question of a library set; 404 covers both missing set and missing question. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public AdminQuestionCreatedDto getQuestion(String rawQuestionSetId, String rawQuestionId) {
        requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        UUID questionId = requireUuid(rawQuestionId, "questionId");
        repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        QuestionRow row = repository.findQuestion(questionSetId, questionId)
                .orElseThrow(AdminQuestionSetService::questionNotFound);
        return toCreatedQuestion(row, row.seq());
    }

    /** T58: create a standalone library set with optional inline questions. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionSetLibraryDetailDto createQuestionSet(
            CreateQuestionSetWithQuestionsRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        if (request == null) {
            throw AuthException.validation("request", "请求不能为空");
        }
        PracticeSkill skill = requireCreateSkill(request.skill());
        String title = requireCreateTitle(request.title());
        String level = resolveCreateLevel(request.level());
        String instructions = normalizeOptionalText(request.instructions(), "instructions", MAX_INSTRUCTIONS_LENGTH);
        String passageText = optionalMultilineText(request.passageText());
        String audioUrl = normalizeOptionalText(request.audioUrl(), "audioUrl", MAX_AUDIO_URL_LENGTH);
        Integer durationSeconds = normalizeDuration(request.durationSeconds());
        String scene = normalizeOptionalText(request.topic(), "topic", MAX_SCENE_LENGTH);
        List<PreparedSetQuestion> prepared = prepareSetQuestions(request.questions());

        UUID id = UUID.randomUUID();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        AdminQuestionSetWriteRow row = new AdminQuestionSetWriteRow(
                id, title, skill, level, audioUrl, instructions, passageText,
                durationSeconds, scene, null, now);
        repository.createQuestionSet(row);
        for (PreparedSetQuestion question : prepared) {
            repository.createQuestion(id, question.toRow(), now);
        }
        recordAudit(ACTION_QUESTION_SET_CREATE, actorUserId, clientIp, id, List.of());
        questionSetCache.evict();
        return toCreatedDetail(row, prepared);
    }

    /** T58: append one question to a standalone library set; blank number appends last. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionCreatedDto addQuestion(
            String rawQuestionSetId,
            AdminQuestionBody body,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        PreparedSetQuestion prepared = prepareSetQuestion(body);
        List<QuestionRow> existing = repository.findQuestions(questionSetId);
        int number;
        if (body.number() == null) {
            number = existing.stream().mapToInt(QuestionRow::seq).max().orElse(0) + 1;
        } else {
            number = requirePositiveNumber(body.number());
            boolean duplicate = existing.stream().anyMatch(question -> question.seq() == number);
            if (duplicate) {
                throw numberDuplicated();
            }
        }
        QuestionRow row = prepared.withNumber(number).toRow();
        repository.createQuestion(questionSetId, row, Instant.now().truncatedTo(ChronoUnit.MILLIS));
        repository.touchQuestionSet(questionSetId, Instant.now().truncatedTo(ChronoUnit.MILLIS));
        recordAudit(ACTION_QUESTION_CREATE, actorUserId, clientIp, questionSetId, List.of());
        questionSetCache.evict();
        return toCreatedQuestion(row, number);
    }

    /** T58: edit one question of a library set (number/content/answer/explanation/type). */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionCreatedDto updateQuestion(
            String rawQuestionSetId,
            String rawQuestionId,
            AdminQuestionBody body,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        UUID questionId = requireUuid(rawQuestionId, "questionId");
        if (body == null) {
            throw AuthException.validation("request", "请求不能为空");
        }
        repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        QuestionRow existing = repository.findQuestion(questionSetId, questionId)
                .orElseThrow(AdminQuestionSetService::questionNotFound);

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

        int seq = existing.seq();
        if (body.number() != null) {
            int nextSeq = requirePositiveNumber(body.number());
            if (nextSeq != existing.seq()) {
                List<QuestionRow> all = repository.findQuestions(questionSetId);
                boolean duplicate = all.stream()
                        .anyMatch(question -> !question.id().equals(questionId) && question.seq() == nextSeq);
                if (duplicate) {
                    throw numberDuplicated();
                }
            }
            seq = nextSeq;
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        repository.updateQuestion(
                questionSetId, questionId, validated.type(), validated.contentJson(),
                validated.answerJson(), validated.explanationJson(), seq, now);
        recordAudit(ACTION_QUESTION_UPDATE, actorUserId, clientIp, questionSetId, List.of());
        questionSetCache.evict();
        QuestionRow saved = new QuestionRow(
                questionId, seq, validated.type(), validated.contentJson(),
                validated.answerJson(), validated.explanationJson());
        return toCreatedQuestion(saved, seq);
    }

    /** T58: delete one question and compact the remaining seq values into 1..n. */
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
        repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        List<QuestionRow> questions = repository.findQuestions(questionSetId);
        QuestionRow target = questions.stream()
                .filter(question -> question.id().equals(questionId))
                .findFirst()
                .orElseThrow(AdminQuestionSetService::questionNotFound);
        int maxSeq = questions.stream().mapToInt(QuestionRow::seq).max().orElse(target.seq());
        // 保留旧接口语义：题组至少留一道题，清空请直接删题组。
        if (questions.size() <= 1) {
            throw AdminException.of(HttpStatus.CONFLICT,
                    AdminPracticeErrorCodes.QUESTION_LAST_ONE,
                    AdminPracticeErrorCodes.MESSAGE_QUESTION_LAST_ONE);
        }
        try {
            repository.deleteQuestion(questionSetId, questionId);
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw AdminException.of(HttpStatus.CONFLICT,
                    AdminPracticeErrorCodes.QUESTION_IN_USE,
                    AdminPracticeErrorCodes.MESSAGE_QUESTION_IN_USE);
        }
        repository.compactSeqsAfterDelete(questionSetId, target.seq(), maxSeq + 1);
        repository.touchQuestionSet(questionSetId, Instant.now().truncatedTo(ChronoUnit.MILLIS));
        recordAudit(ACTION_QUESTION_DELETE, actorUserId, clientIp, questionSetId, List.of());
        questionSetCache.evict();
        return new AdminQuestionDeletedDto(true);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionSetItemDto updateQuestionSet(
            String rawQuestionSetId,
            PatchAdminQuestionSetRequest request,
            String clientIp
    ) {
        UUID actorUserId = requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        AdminQuestionSetListRow current = repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);

        String title = current.title();
        if (request != null && request.title() != null) {
            title = normalizeTitle(request.title());
        }
        String scene = current.scene();
        if (request != null && request.scene() != null) {
            scene = normalizeScene(request.scene());
        }
        String difficulty = current.difficulty();
        if (request != null && request.difficulty() != null) {
            difficulty = normalizeDifficulty(request.difficulty());
        }
        boolean published = request != null && request.published() != null
                ? request.published()
                : current.published();
        int sortOrder = current.sortOrder();
        if (request != null && request.sortOrder() != null) {
            sortOrder = normalizeSortOrder(request.sortOrder());
        }
        String partLabel = current.partLabel();
        if (request != null && request.hasPartLabel() && request.partLabel() != null) {
            partLabel = normalizeOptionalText(request.partLabel(), "partLabel", MAX_PART_LABEL_LENGTH);
        }
        String instructions = request != null && request.hasInstructions()
                ? normalizeOptionalText(request.instructions(), "instructions", MAX_INSTRUCTIONS_LENGTH)
                : current.instructions();
        String passageText = request != null && request.hasPassageText()
                ? normalizeOptionalText(request.passageText(), "passageText", MAX_PASSAGE_TEXT_LENGTH)
                : current.passageText();
        String sourceLabel = request != null && request.hasSourceLabel()
                ? normalizeOptionalText(request.sourceLabel(), "sourceLabel", MAX_SOURCE_LABEL_LENGTH)
                : current.selfSourceLabel();
        String audioUrl = request != null && request.hasAudioUrl()
                ? normalizeOptionalText(request.audioUrl(), "audioUrl", MAX_AUDIO_URL_LENGTH)
                : current.audioUrl();
        String level = current.level();
        if (request != null && request.hasLevel()) {
            level = normalizeLevel(request.level());
        }

        List<String> changedFields = new ArrayList<>();
        if (!Objects.equals(title, current.title())) {
            changedFields.add("title");
        }
        if (!Objects.equals(scene, current.scene())) {
            changedFields.add("scene");
        }
        if (!Objects.equals(difficulty, current.difficulty())) {
            changedFields.add("difficulty");
        }
        if (published != current.published()) {
            changedFields.add("published");
        }
        if (sortOrder != current.sortOrder()) {
            changedFields.add("sortOrder");
        }
        if (!Objects.equals(partLabel, current.partLabel())) {
            changedFields.add("partLabel");
        }
        if (!Objects.equals(instructions, current.instructions())) {
            changedFields.add("instructions");
        }
        if (!Objects.equals(passageText, current.passageText())) {
            changedFields.add("passageText");
        }
        if (!Objects.equals(sourceLabel, current.selfSourceLabel())) {
            changedFields.add("sourceLabel");
        }
        if (!Objects.equals(audioUrl, current.audioUrl())) {
            changedFields.add("audioUrl");
        }
        if (!Objects.equals(level, current.level())) {
            changedFields.add("level");
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        int updated = repository.updateQuestionSet(
                questionSetId, title, scene, difficulty, published, sortOrder,
                partLabel, instructions, passageText, sourceLabel, audioUrl, level, now);
        if (updated == 0) {
            throw questionSetNotFound();
        }
        recordAudit(ACTION_QUESTION_SET_UPDATE, actorUserId, clientIp, questionSetId, changedFields);
        questionSetCache.evict();
        AdminQuestionSetListRow saved = repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        return toItem(saved);
    }

    /**
     * Physically deletes a standalone question set and its questions (questions first, then the
     * set). Sets attached to an exam paper are refused with 409 so the paper stays consistent;
     * they must be removed from the paper page.
     */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public AdminQuestionSetDeletedDto deleteQuestionSet(String rawQuestionSetId, String clientIp) {
        UUID actorUserId = requireAdmin();
        UUID questionSetId = requireUuid(rawQuestionSetId, "questionSetId");
        AdminQuestionSetListRow current = repository.findQuestionSet(questionSetId)
                .orElseThrow(AdminQuestionSetService::questionSetNotFound);
        if (current.paperId() != null) {
            throw AdminException.of(
                    HttpStatus.CONFLICT,
                    AdminPracticeErrorCodes.QUESTION_SET_IN_PAPER,
                    AdminPracticeErrorCodes.MESSAGE_QUESTION_SET_IN_PAPER);
        }
        repository.deleteQuestions(questionSetId);
        int deleted = repository.deleteQuestionSet(questionSetId);
        if (deleted == 0) {
            throw questionSetNotFound();
        }
        recordAudit(ACTION_QUESTION_SET_DELETE, actorUserId, clientIp, questionSetId, List.of());
        questionSetCache.evict();
        return new AdminQuestionSetDeletedDto(true);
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

    private List<PreparedSetQuestion> prepareSetQuestions(List<AdminQuestionBody> rawQuestions) {
        if (rawQuestions == null || rawQuestions.isEmpty()) {
            return List.of();
        }
        if (rawQuestions.size() > MAX_QUESTIONS_PER_SET) {
            throw AuthException.validation("questions", "题目数量不能超过 200 道");
        }
        Set<Integer> used = new HashSet<>();
        List<PreparedSetQuestion> prepared = new ArrayList<>(rawQuestions.size());
        int next = 1;
        for (AdminQuestionBody body : rawQuestions) {
            if (body == null) {
                throw AuthException.validation("questions", "题目不能为空");
            }
            int number;
            if (body.number() == null) {
                while (used.contains(next)) {
                    next++;
                }
                number = next;
                used.add(number);
                next++;
            } else {
                number = requirePositiveNumber(body.number());
                if (!used.add(number)) {
                    throw numberDuplicated();
                }
            }
            prepared.add(prepareSetQuestion(body).withNumber(number));
        }
        return prepared;
    }

    private PreparedSetQuestion prepareSetQuestion(AdminQuestionBody body) {
        if (body == null) {
            throw AuthException.validation("questions", "题目不能为空");
        }
        QuestionType type = parseQuestionType(body.type());
        QuestionShapeValidator.ValidatedQuestion validated =
                shapeValidator.validate(type, body.content(), body.answer(), body.explanation());
        return new PreparedSetQuestion(
                UUID.randomUUID(),
                0,
                validated.type(),
                validated.content(),
                validated.answer(),
                validated.explanation(),
                validated.contentJson(),
                validated.answerJson(),
                validated.explanationJson());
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

    private static PracticeSkill requireCreateSkill(String rawSkill) {
        String value = trimToNull(rawSkill);
        if (value == null) {
            throw AuthException.validation("skill", "技能不能为空");
        }
        try {
            return PracticeSkill.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("skill", "技能只能是 LISTENING、READING、WRITING 或 SPEAKING");
        }
    }

    private static String requireCreateTitle(String rawTitle) {
        String title = trimToNull(rawTitle);
        if (title == null) {
            throw AuthException.validation("title", "标题不能为空");
        }
        if (title.length() > MAX_CREATE_TITLE_LENGTH) {
            throw AuthException.validation("title", "标题不能超过 200 个字");
        }
        return title;
    }

    private static String resolveCreateLevel(String rawLevel) {
        String value = trimToNull(rawLevel);
        if (value == null) {
            return AdminQuestionSetLevel.B1.name();
        }
        try {
            return AdminQuestionSetLevel.valueOf(value).name();
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("level",
                    "等级必须是 " + AdminQuestionSetLevel.allowedValues() + " 之一");
        }
    }

    private static Integer normalizeDuration(Integer rawDuration) {
        if (rawDuration == null) {
            return null;
        }
        if (rawDuration < 0 || rawDuration > MAX_DURATION_SECONDS) {
            throw AuthException.validation("durationSeconds", "时长必须在 0 到 86400 秒之间");
        }
        return rawDuration;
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
            throw AuthException.validation("passageText", "阅读原文不能超过 20000 个字");
        }
        return stripped;
    }

    private static AdminQuestionSetLibraryDetailDto toCreatedDetail(
            AdminQuestionSetWriteRow row,
            List<PreparedSetQuestion> prepared
    ) {
        List<AdminQuestionSetQuestionBriefDto> briefs = prepared.stream()
                .map(question -> new AdminQuestionSetQuestionBriefDto(
                        question.number(),
                        question.type().name(),
                        QuestionTypeLabels.labelOf(question.type()),
                        truncate(question.content().prompt(), MAX_PROMPT_PREVIEW_LENGTH)))
                .toList();
        return new AdminQuestionSetLibraryDetailDto(
                row.id().toString(),
                row.title(),
                row.skill().name(),
                row.level(),
                null,
                row.instructions(),
                row.passageText(),
                row.audioUrl(),
                row.scene(),
                null,
                true,
                0,
                row.sourceLabel(),
                null,
                prepared.size(),
                formatUtc(row.createdAt()),
                briefs);
    }

    private AdminQuestionCreatedDto toCreatedQuestion(QuestionRow row, int number) {
        return new AdminQuestionCreatedDto(
                row.id().toString(),
                number,
                row.seq(),
                row.type().name(),
                payloadCodec.readContent(row.contentJson()),
                payloadCodec.readAnswer(row.answerJson()),
                payloadCodec.readExplanation(row.explanationJson()));
    }

    private record PreparedSetQuestion(
            UUID id,
            int number,
            QuestionType type,
            QuestionContent content,
            QuestionAnswer answer,
            QuestionExplanation explanation,
            String contentJson,
            String answerJson,
            String explanationJson
    ) {
        private QuestionRow toRow() {
            return new QuestionRow(id, number, type, contentJson, answerJson, explanationJson);
        }

        private PreparedSetQuestion withNumber(int newNumber) {
            return new PreparedSetQuestion(
                    id, newNumber, type, content, answer, explanation,
                    contentJson, answerJson, explanationJson);
        }
    }

    private void recordAudit(
            String action,
            UUID actorUserId,
            String clientIp,
            UUID questionSetId,
            List<String> changedFields
    ) {
        String traceId = MDC.get("trace_id");
        String note = changedFields.isEmpty()
                ? "questionSetId=" + questionSetId
                : "questionSetId=" + questionSetId + ";fields=" + String.join(",", changedFields);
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
                Instant.now()
        ));
    }

    private static AdminException questionSetNotFound() {
        return AdminException.of(HttpStatus.NOT_FOUND,
                AdminPracticeErrorCodes.QUESTION_SET_NOT_FOUND,
                AdminPracticeErrorCodes.MESSAGE_QUESTION_SET_NOT_FOUND);
    }

    private static int normalizePage(Integer rawPage) {
        if (rawPage == null) {
            return 1;
        }
        if (rawPage < 1) {
            throw AuthException.validation("page", "Must be at least 1.");
        }
        return rawPage;
    }

    private static int normalizeLimit(Integer rawLimit) {
        if (rawLimit == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (rawLimit < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(rawLimit, MAX_PAGE_SIZE);
    }

    private static PracticeSkill optionalSkill(String rawSkill) {
        String value = trimToNull(rawSkill);
        if (value == null) {
            return null;
        }
        try {
            return PracticeSkill.valueOf(value);
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation("skill", "Must be LISTENING, READING, WRITING or SPEAKING.");
        }
    }

    private static UUID optionalUuid(String raw, String field) {
        String value = trimToNull(raw);
        return value == null ? null : requireUuid(value, field);
    }

    private static String normalizeKeyword(String rawKeyword) {
        String keyword = trimToNull(rawKeyword);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw AuthException.validation("keyword", "Must be at most 100 characters.");
        }
        return keyword;
    }

    private static String normalizeTitle(String rawTitle) {
        String title = trimToNull(rawTitle);
        if (title == null || title.length() < MIN_TITLE_LENGTH) {
            throw AuthException.validation("title", "Must be between 1 and 100 characters.");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw AuthException.validation("title", "Must be between 1 and 100 characters.");
        }
        return title;
    }

    private static String normalizeScene(String rawScene) {
        String scene = trimToNull(rawScene);
        if (scene != null && scene.length() > MAX_SCENE_LENGTH) {
            throw AuthException.validation("scene", "Must be at most 32 characters.");
        }
        return scene;
    }

    private static String normalizeDifficulty(String rawDifficulty) {
        String difficulty = trimToNull(rawDifficulty);
        if (difficulty == null) {
            return null;
        }
        if (!"EASY".equals(difficulty) && !"MEDIUM".equals(difficulty) && !"HARD".equals(difficulty)) {
            throw AuthException.validation("difficulty", "Must be EASY, MEDIUM, HARD or null.");
        }
        return difficulty;
    }

    private static int normalizeSortOrder(Integer rawSortOrder) {
        int sortOrder = rawSortOrder;
        if (sortOrder < MIN_SORT_ORDER || sortOrder > MAX_SORT_ORDER) {
            throw AuthException.validation("sortOrder", "Must be between 0 and 9999.");
        }
        return sortOrder;
    }

    private static String normalizeOptionalText(String raw, String field, int maxLength) {
        String value = trimToNull(raw);
        if (value != null && value.length() > maxLength) {
            throw AuthException.validation(field, "Must be at most " + maxLength + " characters.");
        }
        return value;
    }

    private static String normalizeLevel(String rawLevel) {
        String value = trimToNull(rawLevel);
        if (value != null) {
            try {
                return AdminQuestionSetLevel.valueOf(value).name();
            } catch (IllegalArgumentException ex) {
                // fall through to the shared validation error below
            }
        }
        throw AuthException.validation("level",
                "Must be one of " + AdminQuestionSetLevel.allowedValues() + ".");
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

    private static AdminQuestionSetItemDto toItem(AdminQuestionSetListRow row) {
        return new AdminQuestionSetItemDto(
                row.id().toString(),
                row.title(),
                row.skill().name(),
                row.partLabel(),
                row.paperTitle(),
                row.sourceLabel(),
                row.scene(),
                row.difficulty(),
                row.published(),
                row.sortOrder(),
                row.questionCount(),
                formatUtc(row.updatedAt()),
                truncate(row.instructions(), MAX_INSTRUCTIONS_PREVIEW_LENGTH),
                trimToNull(row.audioUrl()) != null);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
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
