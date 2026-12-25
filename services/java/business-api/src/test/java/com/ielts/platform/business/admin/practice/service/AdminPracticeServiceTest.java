package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeLicenseStatus;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetLevel;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetRow;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetListDataDto;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionSetRequest;
import com.ielts.platform.business.admin.practice.repository.AdminPracticeRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Service rules of administrator question-bank management. The repository and audit log are mocked
 * so assertions describe the service contract (validation, seq allocation, conflict translation,
 * audit trail) while SQL lives in {@code mappers/admin/AdminPracticeMapper.xml}.
 */
class AdminPracticeServiceTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID QUESTION_SET_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final String CLIENT_IP = "203.0.113.88";
    private static final String CONTENT_JSON = "{\"prompt\":\"Question 1\",\"options\":[\"A\",\"B\"]}";
    private static final String ANSWER_JSON = "{\"value\":\"A\"}";
    private static final String EXPLANATION_JSON = "{\"text\":\"Because.\"}";

    private AdminPracticeRepository repository;
    private AuditLogRepository auditLogRepository;
    private QuestionSetCache questionSetCache;
    private AdminPracticeService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminPracticeRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        questionSetCache = mock(QuestionSetCache.class);
        service = new AdminPracticeService(
                repository, auditLogRepository, new ObjectMapper(), questionSetCache);
        authenticate(UserRole.ADMIN);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("title longer than 120 characters fails with 400 VALIDATION_ERROR before any write")
    void rejectsTooLongTitle() {
        CreateQuestionSetRequest request = new CreateQuestionSetRequest(
                "x".repeat(121), "READING", "B1", null);

        assertThatThrownBy(() -> service.createQuestionSet(request, CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).anySatisfy(violation -> {
                        assertThat(violation.field()).isEqualTo("title");
                        assertThat(violation.reason()).contains("120");
                    });
                });

        verify(repository, never()).createQuestionSet(any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("illegal skill enum fails with 400 VALIDATION_ERROR")
    void rejectsIllegalSkillEnum() {
        CreateQuestionSetRequest request = new CreateQuestionSetRequest(
                "Reading set 1", "SPEAKING_ADVANCED", "B1", null);

        assertThatThrownBy(() -> service.createQuestionSet(request, CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).extracting("field").contains("skill");
                });

        verify(repository, never()).createQuestionSet(any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("appending a question allocates seq = MAX(seq) + 1 under the parent row lock")
    void appendsQuestionWithMaxSeqPlusOne() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findMaxSeq(QUESTION_SET_ID)).thenReturn(3);

        AdminQuestionDto created = service.appendQuestion(QUESTION_SET_ID.toString(),
                validQuestionRequest(), CLIENT_IP);

        ArgumentCaptor<QuestionRow> captor = ArgumentCaptor.forClass(QuestionRow.class);
        verify(repository).lockQuestionSet(QUESTION_SET_ID);
        verify(repository).createQuestion(eq(QUESTION_SET_ID), captor.capture(), any());
        assertThat(created.seq()).isEqualTo(4);
        assertThat(captor.getValue().seq()).isEqualTo(4);
        assertThat(captor.getValue().type()).isEqualTo(QuestionType.SINGLE_CHOICE);
        assertThat(captor.getValue().contentJson()).isEqualTo(CONTENT_JSON);
        assertThat(captor.getValue().answerJson()).isEqualTo(ANSWER_JSON);
        assertThat(captor.getValue().explanationJson()).isEqualTo(EXPLANATION_JSON);
    }

    @Test
    @DisplayName("unique key conflict on (question_set_id, seq) is translated to 409")
    void translatesUniqueKeyConflictTo409() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findMaxSeq(QUESTION_SET_ID)).thenReturn(3);
        doThrow(new DuplicateKeyException("uk_questions_set_seq"))
                .when(repository).createQuestion(eq(QUESTION_SET_ID), any(), any());

        assertThatThrownBy(() -> service.appendQuestion(QUESTION_SET_ID.toString(),
                validQuestionRequest(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_SEQ_CONFLICT);
                });

        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("creating a question set and appending a question each write one audit row")
    void writesOneAuditRowPerWriteAction() {
        AdminQuestionSetDataDto created = service.createQuestionSet(
                new CreateQuestionSetRequest("Reading set 1", "READING", "B1", null), CLIENT_IP);
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findMaxSeq(QUESTION_SET_ID)).thenReturn(0);

        service.appendQuestion(QUESTION_SET_ID.toString(), validQuestionRequest(), CLIENT_IP);

        ArgumentCaptor<AuditEntry> captor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository, times(2)).record(captor.capture());
        List<AuditEntry> entries = captor.getAllValues();
        assertThat(entries)
                .extracting(AuditEntry::action)
                .containsExactly(AdminPracticeService.ACTION_QUESTION_SET_CREATE,
                        AdminPracticeService.ACTION_QUESTION_CREATE);
        assertThat(entries).allSatisfy(entry -> {
            assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
            assertThat(entry.actorUserId()).isEqualTo(ADMIN_ID);
            assertThat(entry.actorRole()).isEqualTo(UserRole.ADMIN.name());
            assertThat(entry.targetUserId()).isNull();
            assertThat(entry.ipAddress()).isEqualTo(CLIENT_IP);
        });
        assertThat(entries.get(0).note()).contains(created.questionSet().id());
        assertThat(entries.get(1).note()).contains(QUESTION_SET_ID.toString());
        verify(questionSetCache, times(2)).evict();
    }

    @Test
    @DisplayName("creating a listening question set persists the optional audioUrl verbatim")
    void createQuestionSetPersistsAudioUrl() {
        ArgumentCaptor<AdminQuestionSetRow> captor = ArgumentCaptor.forClass(AdminQuestionSetRow.class);

        AdminQuestionSetDataDto created = service.createQuestionSet(
                new CreateQuestionSetRequest("Listening set 1", "LISTENING", "B1", null,
                        "  /audio/listening-sample.wav  "),
                CLIENT_IP);

        verify(repository).createQuestionSet(captor.capture());
        assertThat(captor.getValue().audioUrl()).isEqualTo("/audio/listening-sample.wav");
        assertThat(created.questionSet().audioUrl()).isEqualTo("/audio/listening-sample.wav");
    }

    @Test
    @DisplayName("creating a question set evicts the student cache exactly once")
    void evictsStudentCacheAfterCreateQuestionSet() {
        service.createQuestionSet(
                new CreateQuestionSetRequest("Reading set 1", "READING", "B1", null), CLIENT_IP);

        verify(questionSetCache).evict();
    }

    @Test
    @DisplayName("appending a question evicts the student cache exactly once")
    void evictsStudentCacheAfterAppendQuestion() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findMaxSeq(QUESTION_SET_ID)).thenReturn(0);

        service.appendQuestion(QUESTION_SET_ID.toString(), validQuestionRequest(), CLIENT_IP);

        verify(questionSetCache).evict();
    }

    @Test
    @DisplayName("blank or malformed JSON is rejected with 400 before touching persistence")
    void rejectsBlankOrMalformedJson() {
        for (CreateQuestionRequest invalid : List.of(
                new CreateQuestionRequest("SINGLE_CHOICE", "  ", ANSWER_JSON, null),
                new CreateQuestionRequest("SINGLE_CHOICE", "{bad json", ANSWER_JSON, null),
                new CreateQuestionRequest("SINGLE_CHOICE", CONTENT_JSON, "", null),
                new CreateQuestionRequest("SINGLE_CHOICE", CONTENT_JSON, ANSWER_JSON, "not-json"),
                new CreateQuestionRequest("UNKNOWN_TYPE", CONTENT_JSON, ANSWER_JSON, null))) {
            assertThatThrownBy(() -> service.appendQuestion(QUESTION_SET_ID.toString(), invalid, CLIENT_IP))
                    .isInstanceOf(AuthException.class)
                    .satisfies(ex -> assertThat(((AuthException) ex).status()).isEqualTo(HttpStatus.BAD_REQUEST));
        }

        verifyNoInteractions(repository, auditLogRepository);
    }

    @Test
    @DisplayName("list clamps limit to 100 and binds an escaped title LIKE pattern")
    void listClampsLimitAndEscapesKeyword() {
        when(repository.findQuestionSets(any(), anyInt())).thenReturn(List.of());

        AdminQuestionSetListDataDto first = service.listQuestionSets(999, "100%_a", CLIENT_IP);
        AdminQuestionSetListDataDto second = service.listQuestionSets(null, null, CLIENT_IP);

        assertThat(first.items()).isEmpty();
        assertThat(second.items()).isEmpty();
        verify(repository).findQuestionSets(LikePattern.containsPattern("100%_a"), 100);
        verify(repository).findQuestionSets(null, 20);
    }

    @Test
    @DisplayName("detail exposes answers and explanations; unknown sets yield 404")
    void detailIncludesAnswersAndMissingSetReturns404() {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(new QuestionRow(
                UUID.randomUUID(), 1, QuestionType.SINGLE_CHOICE, CONTENT_JSON, ANSWER_JSON, EXPLANATION_JSON)));
        UUID unknownId = UUID.fromString("99999999-9999-4999-8999-999999999999");
        when(repository.findQuestionSet(unknownId)).thenReturn(Optional.empty());

        AdminQuestionSetDataDto detail = service.getQuestionSet(QUESTION_SET_ID.toString(), CLIENT_IP);
        assertThat(detail.questionSet().level()).isEqualTo("B1");
        assertThat(detail.questionSet().licenseStatus()).isEqualTo("INTERNAL");
        assertThat(detail.questionSet().questions()).hasSize(1);
        assertThat(detail.questionSet().questions().get(0).answer()).isEqualTo(ANSWER_JSON);
        assertThat(detail.questionSet().questions().get(0).explanation()).isEqualTo(EXPLANATION_JSON);

        assertThatThrownBy(() -> service.getQuestionSet(unknownId.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_SET_NOT_FOUND);
                });
    }

    @Test
    @DisplayName("a STUDENT token cannot call administrator question-bank management")
    void rejectsStudentCaller() {
        authenticate(UserRole.STUDENT);

        assertThatThrownBy(() -> service.listQuestionSets(null, null, CLIENT_IP))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("creating a question set with T45 library fields persists them and validates bounds")
    void createQuestionSetPersistsLibraryFields() {
        ArgumentCaptor<AdminQuestionSetRow> captor = ArgumentCaptor.forClass(AdminQuestionSetRow.class);
        CreateQuestionSetRequest request = new CreateQuestionSetRequest(
                "  Reading set 1  ", "READING", "B1", null, null,
                "  Passage 1  ", "  说明  ", "  原文  ", " 人文社科 ",
                "MEDIUM", 7, false, "  自编模拟卷 1  ");

        service.createQuestionSet(request, CLIENT_IP);

        verify(repository).createQuestionSet(captor.capture());
        AdminQuestionSetRow row = captor.getValue();
        assertThat(row.title()).isEqualTo("Reading set 1");
        assertThat(row.partLabel()).isEqualTo("Passage 1");
        assertThat(row.instructions()).isEqualTo("说明");
        assertThat(row.passageText()).isEqualTo("原文");
        assertThat(row.scene()).isEqualTo("人文社科");
        assertThat(row.difficulty()).isEqualTo("MEDIUM");
        assertThat(row.sortOrder()).isEqualTo(7);
        assertThat(row.published()).isFalse();
        assertThat(row.sourceLabel()).isEqualTo("自编模拟卷 1");
        verify(questionSetCache).evict();
    }

    @Test
    @DisplayName("creating a question set defaults sortOrder to 0 and published to true")
    void createQuestionSetAppliesLibraryDefaults() {
        ArgumentCaptor<AdminQuestionSetRow> captor = ArgumentCaptor.forClass(AdminQuestionSetRow.class);

        service.createQuestionSet(
                new CreateQuestionSetRequest("Reading set 1", "READING", "B1", null), CLIENT_IP);

        verify(repository).createQuestionSet(captor.capture());
        assertThat(captor.getValue().sortOrder()).isZero();
        assertThat(captor.getValue().published()).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidLibraryFields")
    @DisplayName("illegal library field values fail with 400 VALIDATION_ERROR naming the field")
    void rejectsInvalidLibraryFields(String caseName, CreateQuestionSetRequest request, String field) {
        assertThatThrownBy(() -> service.createQuestionSet(request, CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).extracting("field").contains(field);
                });

        verify(repository, never()).createQuestionSet(any());
        verifyNoInteractions(auditLogRepository);
    }

    private static Stream<Arguments> invalidLibraryFields() {
        return Stream.of(
                Arguments.of("partLabel too long",
                        libraryRequest("x".repeat(33), null, null, null, null, null), "partLabel"),
                Arguments.of("instructions too long",
                        libraryRequest(null, "x".repeat(1001), null, null, null, null), "instructions"),
                Arguments.of("passageText too long",
                        libraryRequest(null, null, "x".repeat(20001), null, null, null), "passageText"),
                Arguments.of("scene too long",
                        libraryRequest(null, null, null, "x".repeat(33), null, null), "scene"),
                Arguments.of("illegal difficulty",
                        libraryRequest(null, null, null, null, "SUPER_HARD", null), "difficulty"),
                Arguments.of("sortOrder negative",
                        libraryRequest(null, null, null, null, null, -1), "sortOrder"),
                Arguments.of("sortOrder too large",
                        libraryRequest(null, null, null, null, null, 10000), "sortOrder"),
                Arguments.of("sourceLabel too long",
                        new CreateQuestionSetRequest("Reading set 1", "READING", "B1", null, null,
                                null, null, null, null, null, null, null, "x".repeat(65)),
                        "sourceLabel"));
    }

    private static CreateQuestionSetRequest libraryRequest(
            String partLabel,
            String instructions,
            String passageText,
            String scene,
            String difficulty,
            Integer sortOrder
    ) {
        return new CreateQuestionSetRequest("Reading set 1", "READING", "B1", null, null,
                partLabel, instructions, passageText, scene, difficulty, sortOrder, null, null);
    }

    @ParameterizedTest(name = "level={0}")
    @MethodSource("invalidLevels")
    @DisplayName("missing or illegal level fails with 400 VALIDATION_ERROR pointing to level")
    void rejectsMissingOrIllegalLevel(String rawLevel) {
        CreateQuestionSetRequest request =
                new CreateQuestionSetRequest("Reading set 1", "READING", rawLevel, null);

        assertThatThrownBy(() -> service.createQuestionSet(request, CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).anySatisfy(violation -> {
                        assertThat(violation.field()).isEqualTo("level");
                        assertThat(violation.reason()).contains(AdminQuestionSetLevel.allowedValues());
                    });
                });

        verifyNoInteractions(repository, auditLogRepository);
    }

    @ParameterizedTest(name = "level={0}")
    @MethodSource("allowedLevels")
    @DisplayName("every whitelisted level is persisted and returned verbatim")
    void acceptsAllowedLevels(String level) {
        ArgumentCaptor<AdminQuestionSetRow> captor = ArgumentCaptor.forClass(AdminQuestionSetRow.class);

        AdminQuestionSetDataDto created = service.createQuestionSet(
                new CreateQuestionSetRequest("Reading set 1", "READING", level, null), CLIENT_IP);

        verify(repository).createQuestionSet(captor.capture());
        assertThat(captor.getValue().level()).isEqualTo(level);
        assertThat(created.questionSet().level()).isEqualTo(level);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidQuestionPayloads")
    @DisplayName("invalid content/answer/explanation structures fail with 400 and point to the field")
    void rejectsStructurallyInvalidQuestionPayloads(
            String caseName, CreateQuestionRequest request, String expectedField
    ) {
        assertThatThrownBy(() -> service.appendQuestion(QUESTION_SET_ID.toString(), request, CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).extracting("field").contains(expectedField);
                });

        verifyNoInteractions(repository, auditLogRepository);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validQuestionPayloads")
    @DisplayName("structurally valid payloads pass validation and are persisted verbatim")
    void acceptsValidQuestionPayloads(String caseName, CreateQuestionRequest request) {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findMaxSeq(QUESTION_SET_ID)).thenReturn(0);

        AdminQuestionDto created = service.appendQuestion(QUESTION_SET_ID.toString(), request, CLIENT_IP);

        ArgumentCaptor<QuestionRow> captor = ArgumentCaptor.forClass(QuestionRow.class);
        verify(repository).createQuestion(eq(QUESTION_SET_ID), captor.capture(), any());
        assertThat(created.content()).isEqualTo(request.content());
        assertThat(created.answer()).isEqualTo(request.answer());
        assertThat(captor.getValue().contentJson()).isEqualTo(request.content());
        assertThat(captor.getValue().answerJson()).isEqualTo(request.answer());
        assertThat(captor.getValue().explanationJson()).isEqualTo(request.explanation());
        verify(auditLogRepository).record(any());
    }

    private static Stream<Arguments> invalidLevels() {
        return Stream.of(
                Arguments.of((String) null),
                Arguments.of("  "),
                Arguments.of("UNSPECIFIED"),
                Arguments.of("B3"),
                Arguments.of("b1"),
                Arguments.of("ADVANCED"));
    }

    private static Stream<String> allowedLevels() {
        return Arrays.stream(AdminQuestionSetLevel.values()).map(Enum::name);
    }

    private static Stream<Arguments> invalidQuestionPayloads() {
        return Stream.of(
                Arguments.of("content missing prompt",
                        new CreateQuestionRequest("SINGLE_CHOICE",
                                "{\"options\":[\"A\",\"B\"]}", ANSWER_JSON, null),
                        "content.prompt"),
                Arguments.of("content blank prompt",
                        new CreateQuestionRequest("SINGLE_CHOICE",
                                "{\"prompt\":\"  \",\"options\":[\"A\",\"B\"]}", ANSWER_JSON, null),
                        "content.prompt"),
                Arguments.of("content not an object",
                        new CreateQuestionRequest("SINGLE_CHOICE", "[]", ANSWER_JSON, null),
                        "content"),
                Arguments.of("SINGLE_CHOICE options missing",
                        new CreateQuestionRequest("SINGLE_CHOICE", "{\"prompt\":\"Q\"}", ANSWER_JSON, null),
                        "content.options"),
                Arguments.of("SINGLE_CHOICE options fewer than 2",
                        new CreateQuestionRequest("SINGLE_CHOICE",
                                "{\"prompt\":\"Q\",\"options\":[\"A\"]}", "{\"value\":\"A\"}", null),
                        "content.options"),
                Arguments.of("SINGLE_CHOICE options with blank element",
                        new CreateQuestionRequest("SINGLE_CHOICE",
                                "{\"prompt\":\"Q\",\"options\":[\"A\",\" \"]}", "{\"value\":\"A\"}", null),
                        "content.options"),
                Arguments.of("SINGLE_CHOICE answer.value not in options",
                        new CreateQuestionRequest("SINGLE_CHOICE", CONTENT_JSON, "{\"value\":\"C\"}", null),
                        "answer.value"),
                Arguments.of("answer missing value",
                        new CreateQuestionRequest("SHORT_ANSWER", "{\"prompt\":\"Q\"}", "{}", null),
                        "answer.value"),
                Arguments.of("answer not an object",
                        new CreateQuestionRequest("SHORT_ANSWER", "{\"prompt\":\"Q\"}", "\"A\"", null),
                        "answer"),
                Arguments.of("TRUE_FALSE_NOT_GIVEN wrong verdict",
                        new CreateQuestionRequest("TRUE_FALSE_NOT_GIVEN",
                                "{\"prompt\":\"Q\"}", "{\"value\":\"YES\"}", null),
                        "answer.value"),
                Arguments.of("TRUE_FALSE_NOT_GIVEN lowercase verdict",
                        new CreateQuestionRequest("TRUE_FALSE_NOT_GIVEN",
                                "{\"prompt\":\"Q\"}", "{\"value\":\"true\"}", null),
                        "answer.value"),
                Arguments.of("explanation missing text",
                        new CreateQuestionRequest("SHORT_ANSWER", "{\"prompt\":\"Q\"}",
                                "{\"value\":\"A\"}", "{}"),
                        "explanation.text"),
                Arguments.of("explanation blank text",
                        new CreateQuestionRequest("SHORT_ANSWER", "{\"prompt\":\"Q\"}",
                                "{\"value\":\"A\"}", "{\"text\":\"  \"}"),
                        "explanation.text"),
                Arguments.of("explanation not an object",
                        new CreateQuestionRequest("SHORT_ANSWER", "{\"prompt\":\"Q\"}",
                                "{\"value\":\"A\"}", "\"because\""),
                        "explanation"),
                Arguments.of("ESSAY minWords below 50",
                        new CreateQuestionRequest("ESSAY",
                                "{\"prompt\":\"Write.\",\"minWords\":49}", "{}", null),
                        "content.minWords"),
                Arguments.of("ESSAY with options",
                        new CreateQuestionRequest("ESSAY",
                                "{\"prompt\":\"Write.\",\"options\":[\"A\",\"B\"]}", "{}", null),
                        "content.options"),
                Arguments.of("ESSAY with an answer value",
                        new CreateQuestionRequest("ESSAY", "{\"prompt\":\"Write.\"}",
                                "{\"value\":\"A\"}", null),
                        "answer.value"),
                Arguments.of("SPEAKING_PROMPT with illegal part",
                        new CreateQuestionRequest("SPEAKING_PROMPT",
                                "{\"prompt\":\"Talk.\",\"part\":\"PART4\"}", "{}", null),
                        "content.part"),
                Arguments.of("SPEAKING_PROMPT with more than 5 bulletPoints",
                        new CreateQuestionRequest("SPEAKING_PROMPT",
                                "{\"prompt\":\"Talk.\",\"bulletPoints\":"
                                        + "[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\"]}",
                                "{}", null),
                        "content.bulletPoints"));
    }

    private static Stream<Arguments> validQuestionPayloads() {
        return Stream.of(
                Arguments.of("single choice with explanation", validQuestionRequest()),
                Arguments.of("single choice answer given as an option label",
                        new CreateQuestionRequest("SINGLE_CHOICE", CONTENT_JSON, "{\"value\":\"B\"}", null)),
                Arguments.of("single choice answer given as the option text",
                        new CreateQuestionRequest("SINGLE_CHOICE",
                                "{\"prompt\":\"Q\",\"options\":[\"reduce traffic\",\"raise taxes\"]}",
                                "{\"value\":\"reduce traffic\"}", null)),
                Arguments.of("TRUE_FALSE_NOT_GIVEN with NOT GIVEN",
                        new CreateQuestionRequest("TRUE_FALSE_NOT_GIVEN", "{\"prompt\":\"Statement\"}",
                                "{\"value\":\"NOT GIVEN\"}", null)),
                Arguments.of("TRUE_FALSE_NOT_GIVEN with FALSE and explanation",
                        new CreateQuestionRequest("TRUE_FALSE_NOT_GIVEN", "{\"prompt\":\"Statement\"}",
                                "{\"value\":\"FALSE\"}", EXPLANATION_JSON)),
                Arguments.of("SHORT_ANSWER without options or explanation",
                        new CreateQuestionRequest("SHORT_ANSWER", "{\"prompt\":\"Name a city\"}",
                                "{\"value\":\"London\"}", null)),
                Arguments.of("ESSAY with prompt and minWords",
                        new CreateQuestionRequest("ESSAY",
                                "{\"prompt\":\"Write an essay.\",\"minWords\":250}",
                                "{}", null)),
                Arguments.of("SPEAKING_PROMPT with part and bulletPoints",
                        new CreateQuestionRequest("SPEAKING_PROMPT",
                                "{\"prompt\":\"Describe a trip.\",\"part\":\"PART2\","
                                        + "\"bulletPoints\":[\"where\",\"why\"]}",
                                "{}", null)));
    }

    private static CreateQuestionRequest validQuestionRequest() {
        return new CreateQuestionRequest("SINGLE_CHOICE", CONTENT_JSON, ANSWER_JSON, EXPLANATION_JSON);
    }

    private static AdminQuestionSetRow questionSetRow() {
        return new AdminQuestionSetRow(
                QUESTION_SET_ID,
                "Reading set 1",
                PracticeSkill.READING,
                "B1",
                null,
                AdminPracticeLicenseStatus.INTERNAL,
                3,
                Instant.parse("2026-12-24T08:00:00Z"));
    }

    private static void authenticate(UserRole role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", ADMIN_ID.toString())
                .claim("role", role.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(role)))));
    }
}
