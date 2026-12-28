package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetListRow;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetQuestionBriefRow;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetItemDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetLibraryDetailDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionSetPagedDataDto;
import com.ielts.platform.business.admin.practice.dto.PatchAdminQuestionSetRequest;
import com.ielts.platform.business.admin.practice.repository.AdminQuestionSetRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T42 service tests for {@code /api/v1/admin/question-sets}: pagination bounds, PATCH validation,
 * single audit row with field names only, cache eviction and ADMIN-only access.
 */
class AdminQuestionSetServiceTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID QUESTION_SET_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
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
    @DisplayName("list defaults to page=1 limit=20 and maps the item fields")
    void listDefaultsAndMapsItems() {
        when(repository.countQuestionSets(null, null, null, null)).thenReturn(2L);
        when(repository.findQuestionSets(null, null, null, null, 20, 0)).thenReturn(List.of(
                currentRow()));

        AdminQuestionSetPagedDataDto data = service.listQuestionSets(null, null, null, null, null, null);

        assertThat(data.page()).isEqualTo(1);
        assertThat(data.pageSize()).isEqualTo(20);
        assertThat(data.total()).isEqualTo(2L);
        assertThat(data.items()).singleElement().satisfies(item -> {
            assertThat(item.id()).isEqualTo(QUESTION_SET_ID.toString());
            assertThat(item.title()).isEqualTo("Test 1 Part 1");
            assertThat(item.skill()).isEqualTo("LISTENING");
            assertThat(item.partLabel()).isEqualTo("Part 1");
            assertThat(item.paperTitle()).isEqualTo("自编模拟卷 1 · 完整一套");
            assertThat(item.sourceLabel()).isEqualTo("自编模拟卷 1");
            assertThat(item.scene()).isEqualTo("日常生活");
            assertThat(item.difficulty()).isEqualTo("MEDIUM");
            assertThat(item.published()).isTrue();
            assertThat(item.sortOrder()).isEqualTo(1);
            assertThat(item.questionCount()).isEqualTo(10);
            assertThat(item.updatedAt()).isEqualTo("2026-12-24T08:00:00Z");
        });
        verify(repository).countQuestionSets(null, null, null, null);
        verify(repository).findQuestionSets(null, null, null, null, 20, 0);
    }

    @Test
    @DisplayName("page=0 fails with 400 VALIDATION_ERROR before any repository call")
    void pageZeroIsRejected() {
        assertThatThrownBy(() -> service.listQuestionSets(null, 0, null, null, null, null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.details()).anySatisfy(violation ->
                            assertThat(violation.field()).isEqualTo("page"));
                });
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("limit above 100 is clamped to 100 and limit below 1 is rejected")
    void limitBounds() {
        when(repository.countQuestionSets(null, null, null, null)).thenReturn(0L);
        when(repository.findQuestionSets(null, null, null, null, 100, 0)).thenReturn(List.of());

        AdminQuestionSetPagedDataDto clamped =
                service.listQuestionSets(500, 1, null, null, null, null);
        assertThat(clamped.pageSize()).isEqualTo(100);
        verify(repository).findQuestionSets(null, null, null, null, 100, 0);

        assertThatThrownBy(() -> service.listQuestionSets(0, 1, null, null, null, null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .anySatisfy(violation -> assertThat(violation.field()).isEqualTo("limit")));
    }

    @Test
    @DisplayName("list applies filters and second page offset")
    void listAppliesFiltersAndOffset() {
        UUID paperId = UUID.fromString("33333333-3333-4333-8333-333333333333");
        when(repository.countQuestionSets(eq("READING"), eq(paperId), any(), eq(false))).thenReturn(21L);
        when(repository.findQuestionSets(eq("READING"), eq(paperId), any(), eq(false), eq(10), eq(10)))
                .thenReturn(List.of(currentRow()));

        AdminQuestionSetPagedDataDto data = service.listQuestionSets(
                10, 2, "READING", paperId.toString(), "test", false);

        assertThat(data.page()).isEqualTo(2);
        assertThat(data.pageSize()).isEqualTo(10);
        verify(repository).countQuestionSets(eq("READING"), eq(paperId), any(String.class), eq(false));
        verify(repository).findQuestionSets(
                eq("READING"), eq(paperId), any(String.class), eq(false), eq(10), eq(10));
    }

    @Test
    @DisplayName("PATCH updates fields, writes one audit row with field names only and evicts cache")
    void patchUpdatesAndAuditsOnce() {
        AdminQuestionSetListRow before = currentRow();
        AdminQuestionSetListRow after = new AdminQuestionSetListRow(
                QUESTION_SET_ID, "New title", PracticeSkill.LISTENING, "Part 1",
                "自编模拟卷 1 · 完整一套", "自编模拟卷 1", "旅游", "HARD", false, 5, 10,
                Instant.parse("2026-12-24T09:00:00Z"));
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(before), Optional.of(after));
        when(repository.updateQuestionSet(eq(QUESTION_SET_ID), eq("New title"), eq("旅游"), eq("HARD"),
                eq(false), eq(5), eq("Part 1"), isNull(), isNull(), isNull(), isNull(), isNull(),
                any(Instant.class))).thenReturn(1);

        PatchAdminQuestionSetRequest request = new PatchAdminQuestionSetRequest(
                "  New title ", "旅游", "HARD", false, 5);
        AdminQuestionSetItemDto result = service.updateQuestionSet(
                QUESTION_SET_ID.toString(), request, CLIENT_IP);

        assertThat(result.title()).isEqualTo("New title");
        assertThat(result.scene()).isEqualTo("旅游");
        assertThat(result.difficulty()).isEqualTo("HARD");
        assertThat(result.published()).isFalse();
        assertThat(result.sortOrder()).isEqualTo(5);
        assertThat(result.updatedAt()).isEqualTo("2026-12-24T09:00:00Z");

        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        AuditEntry audit = auditCaptor.getValue();
        assertThat(audit.action()).isEqualTo(AdminQuestionSetService.ACTION_QUESTION_SET_UPDATE);
        assertThat(audit.actorUserId()).isEqualTo(ADMIN_ID);
        assertThat(audit.actorRole()).isEqualTo("ADMIN");
        assertThat(audit.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
        assertThat(audit.note()).isEqualTo(
                "questionSetId=" + QUESTION_SET_ID + ";fields=title,scene,difficulty,published,sortOrder");
        assertThat(audit.note()).doesNotContain("New title").doesNotContain("旅游").doesNotContain("HARD");
        verify(questionSetCache).evict();
    }

    @Test
    @DisplayName("PATCH with blank difficulty clears it to null and audits only the changed field")
    void patchClearsDifficulty() {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(currentRow()));
        when(repository.updateQuestionSet(eq(QUESTION_SET_ID), eq("Test 1 Part 1"), eq("日常生活"),
                isNull(), eq(true), eq(1), eq("Part 1"), isNull(), isNull(), isNull(), isNull(),
                isNull(), any(Instant.class))).thenReturn(1);

        service.updateQuestionSet(QUESTION_SET_ID.toString(),
                new PatchAdminQuestionSetRequest(null, null, "  ", null, null), CLIENT_IP);

        verify(repository).updateQuestionSet(eq(QUESTION_SET_ID), eq("Test 1 Part 1"), eq("日常生活"),
                isNull(), eq(true), eq(1), eq("Part 1"), isNull(), isNull(), isNull(), isNull(),
                isNull(), any(Instant.class));
        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().note())
                .isEqualTo("questionSetId=" + QUESTION_SET_ID + ";fields=difficulty");
    }

    @ParameterizedTest
    @MethodSource("invalidPatchRequests")
    @DisplayName("PATCH validation failures return 400 VALIDATION_ERROR without writes or audit")
    void patchValidationFailures(PatchAdminQuestionSetRequest request, String field) {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(currentRow()));

        assertThatThrownBy(() -> service.updateQuestionSet(
                QUESTION_SET_ID.toString(), request, CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.details()).anySatisfy(violation ->
                            assertThat(violation.field()).isEqualTo(field));
                });

        verify(repository, never()).updateQuestionSet(any(), any(), any(), any(), anyBoolean(), anyInt(),
                any(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    static Stream<Arguments> invalidPatchRequests() {
        return Stream.of(
                Arguments.of(new PatchAdminQuestionSetRequest("   ", null, null, null, null), "title"),
                Arguments.of(new PatchAdminQuestionSetRequest("x".repeat(101), null, null, null, null), "title"),
                Arguments.of(new PatchAdminQuestionSetRequest(null, "x".repeat(33), null, null, null), "scene"),
                Arguments.of(new PatchAdminQuestionSetRequest(null, null, "SUPER_HARD", null, null), "difficulty"),
                Arguments.of(new PatchAdminQuestionSetRequest(null, null, "EASY", true, -1), "sortOrder"),
                Arguments.of(new PatchAdminQuestionSetRequest(null, null, "EASY", true, 10000), "sortOrder"));
    }

    @Test
    @DisplayName("PATCH of an unknown question set returns 404 and writes no audit")
    void patchUnknownIsNotFound() {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateQuestionSet(
                QUESTION_SET_ID.toString(), new PatchAdminQuestionSetRequest("x", null, null, null, null),
                CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_SET_NOT_FOUND);
                });
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("STUDENT role is denied on list and PATCH")
    void studentIsDenied() {
        authenticate(UserRole.STUDENT);

        assertThatThrownBy(() -> service.listQuestionSets(null, null, null, null, null, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.updateQuestionSet(
                QUESTION_SET_ID.toString(), new PatchAdminQuestionSetRequest("x", null, null, null, null),
                CLIENT_IP))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository);
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("list item exposes instructions preview, hasAudio and resolved source label")
    void listItemExposesLibraryFields() {
        AdminQuestionSetListRow row = new AdminQuestionSetListRow(
                QUESTION_SET_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "Part 1",
                "自编模拟卷 1 · 完整一套", "自编题源", "日常生活", "MEDIUM", true, 1, 10,
                Instant.parse("2026-12-24T08:00:00Z"),
                "B1", "/audio/sample.wav", "x".repeat(120), "passage", null, null);
        when(repository.countQuestionSets(null, null, null, null)).thenReturn(1L);
        when(repository.findQuestionSets(null, null, null, null, 20, 0)).thenReturn(List.of(row));

        AdminQuestionSetPagedDataDto data = service.listQuestionSets(null, null, null, null, null, null);

        AdminQuestionSetItemDto item = data.items().get(0);
        assertThat(item.sourceLabel()).isEqualTo("自编题源");
        assertThat(item.instructions()).hasSize(80);
        assertThat(item.hasAudio()).isTrue();
        assertThat(item.partLabel()).isEqualTo("Part 1");
    }

    @Test
    @DisplayName("PATCH clears clearable text fields and edits partLabel / level while keeping null absent values")
    void patchNewLibraryFields() {
        AdminQuestionSetListRow current = new AdminQuestionSetListRow(
                QUESTION_SET_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "Part 1",
                "自编模拟卷 1 · 完整一套", "自编题源", "日常生活", "MEDIUM", true, 1, 10,
                Instant.parse("2026-12-24T08:00:00Z"),
                "B1", "/audio/sample.wav", "说明", "原文", "自填题源", null);
        AdminQuestionSetListRow after = new AdminQuestionSetListRow(
                QUESTION_SET_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "Part 2",
                "自编模拟卷 1 · 完整一套", "自编模拟卷 1", "旅游", "HARD", true, 1, 10,
                Instant.parse("2026-12-24T09:00:00Z"),
                "C1", null, null, null, null, null);
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(current), Optional.of(after));
        when(repository.updateQuestionSet(eq(QUESTION_SET_ID), eq("Test 1 Part 1"), eq("旅游"), eq("HARD"),
                eq(true), eq(1), eq("Part 2"), isNull(), isNull(), isNull(), isNull(), eq("C1"),
                any(Instant.class))).thenReturn(1);

        AdminQuestionSetItemDto result = service.updateQuestionSet(QUESTION_SET_ID.toString(),
                new PatchAdminQuestionSetRequest(null, "旅游", "HARD", null, null,
                        "Part 2", null, null, null, null, "C1"),
                CLIENT_IP);

        assertThat(result.sourceLabel()).isEqualTo("自编模拟卷 1");
        assertThat(result.hasAudio()).isFalse();
        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().note()).contains("partLabel", "instructions", "passageText",
                "sourceLabel", "audioUrl", "level");
        assertThat(auditCaptor.getValue().action()).isEqualTo(AdminQuestionSetService.ACTION_QUESTION_SET_UPDATE);
        verify(questionSetCache).evict();
    }

    @Test
    @DisplayName("PATCH rejects blank or illegal level with 400 without writes")
    void patchRejectsBlankLevel() {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(currentRow()));

        assertThatThrownBy(() -> service.updateQuestionSet(QUESTION_SET_ID.toString(),
                new PatchAdminQuestionSetRequest(null, null, null, null, null, null, null, null, null, null, " "),
                CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.details()).anySatisfy(violation ->
                            assertThat(violation.field()).isEqualTo("level"));
                });

        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("detail returns full metadata and question briefs with Chinese type labels")
    void detailReturnsMetadataAndQuestionBriefs() {
        AdminQuestionSetListRow row = new AdminQuestionSetListRow(
                QUESTION_SET_ID, "Test 1 Part 1", PracticeSkill.READING, "Passage 1",
                "自编模拟卷 1 · 完整一套", "自编题源", "人文社科", "MEDIUM", false, 2, 1,
                Instant.parse("2026-12-24T08:00:00Z"),
                "B2", "/audio/sample.wav", "说明", "原文", "自填题源", null);
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(row));
        when(repository.findQuestionBriefs(QUESTION_SET_ID)).thenReturn(List.of(
                new AdminQuestionSetQuestionBriefRow(1, QuestionType.SINGLE_CHOICE, "x".repeat(80))));

        AdminQuestionSetLibraryDetailDto detail = service.getQuestionSetDetail(
                QUESTION_SET_ID.toString(), CLIENT_IP);

        assertThat(detail.title()).isEqualTo("Test 1 Part 1");
        assertThat(detail.partLabel()).isEqualTo("Passage 1");
        assertThat(detail.instructions()).isEqualTo("说明");
        assertThat(detail.passageText()).isEqualTo("原文");
        assertThat(detail.audioUrl()).isEqualTo("/audio/sample.wav");
        assertThat(detail.level()).isEqualTo("B2");
        assertThat(detail.sourceLabel()).isEqualTo("自填题源");
        assertThat(detail.questions()).singleElement().satisfies(question -> {
            assertThat(question.number()).isEqualTo(1);
            assertThat(question.type()).isEqualTo("SINGLE_CHOICE");
            assertThat(question.typeLabel()).isEqualTo("单选题");
            assertThat(question.promptExcerpt()).hasSize(60);
        });
    }

    @Test
    @DisplayName("DELETE removes questions then the standalone set, audits and evicts cache")
    void deleteStandaloneQuestionSet() {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(currentRow()));
        when(repository.deleteQuestions(QUESTION_SET_ID)).thenReturn(10);
        when(repository.deleteQuestionSet(QUESTION_SET_ID)).thenReturn(1);

        AdminQuestionSetDeletedDto result = service.deleteQuestionSet(
                QUESTION_SET_ID.toString(), CLIENT_IP);

        assertThat(result.deleted()).isTrue();
        var order = org.mockito.Mockito.inOrder(repository);
        order.verify(repository).deleteQuestions(QUESTION_SET_ID);
        order.verify(repository).deleteQuestionSet(QUESTION_SET_ID);
        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action()).isEqualTo(AdminQuestionSetService.ACTION_QUESTION_SET_DELETE);
        assertThat(auditCaptor.getValue().note()).contains(QUESTION_SET_ID.toString());
        verify(questionSetCache).evict();
    }

    @Test
    @DisplayName("DELETE of a paper-attached set is refused with 409 and changes nothing")
    void deletePaperAttachedQuestionSetIsConflict() {
        UUID paperId = UUID.fromString("33333333-3333-4333-8333-333333333333");
        AdminQuestionSetListRow row = new AdminQuestionSetListRow(
                QUESTION_SET_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "Part 1",
                "自编模拟卷 1 · 完整一套", "自编题源", "日常生活", "MEDIUM", true, 1, 10,
                Instant.parse("2026-12-24T08:00:00Z"),
                "B1", null, null, null, null, paperId);
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(row));

        assertThatThrownBy(() -> service.deleteQuestionSet(QUESTION_SET_ID.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_SET_IN_PAPER);
                    assertThat(adminEx.getMessage())
                            .isEqualTo("这是试卷里的一个部分，请到试卷里删除");
                });
        verify(repository, never()).deleteQuestions(any());
        verify(repository, never()).deleteQuestionSet(any());
        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("DELETE of an unknown set returns 404 without audit")
    void deleteUnknownQuestionSetIsNotFound() {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteQuestionSet(QUESTION_SET_ID.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> assertThat(((AdminException) ex).status()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("STUDENT role is denied on delete and detail")
    void studentIsDeniedOnDeleteAndDetail() {
        authenticate(UserRole.STUDENT);

        assertThatThrownBy(() -> service.deleteQuestionSet(QUESTION_SET_ID.toString(), CLIENT_IP))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getQuestionSetDetail(QUESTION_SET_ID.toString(), CLIENT_IP))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository, auditLogRepository);
    }

    private static AdminQuestionSetListRow currentRow() {
        return new AdminQuestionSetListRow(
                QUESTION_SET_ID, "Test 1 Part 1", PracticeSkill.LISTENING, "Part 1",
                "自编模拟卷 1 · 完整一套", "自编模拟卷 1", "日常生活", "MEDIUM", true, 1, 10,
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
