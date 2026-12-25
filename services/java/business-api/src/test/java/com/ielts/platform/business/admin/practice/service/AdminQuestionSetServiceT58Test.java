package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetWriteRow;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionBody;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetLibraryDetailDto;
import com.ielts.platform.business.admin.practice.dto.CreateQuestionSetWithQuestionsRequest;
import com.ielts.platform.business.admin.practice.repository.AdminQuestionSetRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** T58 unit tests for creating library question sets with optional inline questions. */
class AdminQuestionSetServiceT58Test {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final String CLIENT_IP = "203.0.113.88";

    private AdminQuestionSetRepository repository;
    private AuditLogRepository auditLogRepository;
    private QuestionSetCache questionSetCache;
    private AdminQuestionSetService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminQuestionSetRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        questionSetCache = mock(QuestionSetCache.class);
        service = new AdminQuestionSetService(repository, auditLogRepository, questionSetCache);
        authenticate(UserRole.ADMIN);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("creating an empty question set returns questionCount=0 and writes one audit row")
    void createsEmptyQuestionSet() {
        AdminQuestionSetLibraryDetailDto detail = service.createQuestionSet(
                new CreateQuestionSetWithQuestionsRequest(
                        "LISTENING",
                        "Part 1 表格填空",
                        null,
                        "Questions 1–10",
                        "   ",
                        "/media/2026/12/x.mp3",
                        600,
                        "听力",
                        null),
                CLIENT_IP);

        ArgumentCaptor<AdminQuestionSetWriteRow> rowCaptor =
                ArgumentCaptor.forClass(AdminQuestionSetWriteRow.class);
        verify(repository).createQuestionSet(rowCaptor.capture());
        AdminQuestionSetWriteRow row = rowCaptor.getValue();
        assertThat(row.title()).isEqualTo("Part 1 表格填空");
        assertThat(row.skill()).isEqualTo(PracticeSkill.LISTENING);
        assertThat(row.level()).isEqualTo("B1");
        assertThat(row.scene()).isEqualTo("听力");
        assertThat(row.instructions()).isEqualTo("Questions 1–10");
        assertThat(row.passageText()).isNull();
        assertThat(row.audioUrl()).isEqualTo("/media/2026/12/x.mp3");
        assertThat(row.durationSeconds()).isEqualTo(600);
        assertThat(detail.id()).isEqualTo(row.id().toString());
        assertThat(detail.questionCount()).isEqualTo(0);
        assertThat(detail.questions()).isEmpty();
        verify(repository, never()).createQuestion(any(), any(), any());
        verify(questionSetCache).evict();
        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action())
                .isEqualTo(AdminQuestionSetService.ACTION_QUESTION_SET_CREATE);
    }

    @Test
    @DisplayName("creating a set with two questions numbers them 1 and 2 automatically")
    void createsSetWithTwoQuestions() {
        AdminQuestionSetLibraryDetailDto detail = service.createQuestionSet(
                new CreateQuestionSetWithQuestionsRequest(
                        "LISTENING",
                        "Part 1 表格填空",
                        "A2",
                        null,
                        null,
                        null,
                        null,
                        null,
                        List.of(singleChoiceBody(null), singleChoiceBody(null))),
                CLIENT_IP);

        ArgumentCaptor<QuestionRow> questionCaptor = ArgumentCaptor.forClass(QuestionRow.class);
        verify(repository, times(2)).createQuestion(any(UUID.class), questionCaptor.capture(), any(Instant.class));
        List<QuestionRow> rows = questionCaptor.getAllValues();
        assertThat(rows).extracting(QuestionRow::seq).containsExactly(1, 2);
        assertThat(rows).extracting(QuestionRow::type)
                .containsExactly(QuestionType.SINGLE_CHOICE, QuestionType.SINGLE_CHOICE);
        assertThat(rows.get(0).contentJson()).contains("\"prompt\":\"Question?\"");
        assertThat(rows.get(0).answerJson()).contains("\"value\":\"A\"");
        assertThat(detail.level()).isEqualTo("A2");
        assertThat(detail.questionCount()).isEqualTo(2);
        assertThat(detail.questions()).extracting(q -> q.number()).containsExactly(1, 2);
        assertThat(detail.questions()).extracting(q -> q.type())
                .containsExactly("SINGLE_CHOICE", "SINGLE_CHOICE");
        verify(questionSetCache).evict();
        verify(auditLogRepository).record(any(AuditEntry.class));
    }

    private static AdminQuestionBody singleChoiceBody(Integer number) {
        return new AdminQuestionBody(
                number,
                "SINGLE_CHOICE",
                new QuestionContent("Question?", List.of("Alpha", "Beta"), null, null, List.of()),
                new QuestionAnswer("A"),
                new QuestionExplanation("Because."));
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
