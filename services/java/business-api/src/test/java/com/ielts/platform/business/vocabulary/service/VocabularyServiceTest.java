package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyProgressDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyTodayDataDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service rules of T33: today's batch ordering and new-word top-up, the three review outcomes and
 * the progress counters. Persistence is mocked; SQL lives in
 * {@code mappers/vocabulary/VocabularyMapper.xml}.
 */
class VocabularyServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID DUE_WORD_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID NEW_WORD_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID SECOND_NEW_WORD_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID EXISTING_PROGRESS_ID = UUID.fromString("55555555-5555-4555-8555-555555555555");

    private VocabularyRepository repository;
    private VocabularyService service;

    @BeforeEach
    void setUp() {
        repository = mock(VocabularyRepository.class);
        service = new VocabularyService(repository);
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("today returns due words first and tops up the remaining slots with new words")
    void todayReturnsDueWordsThenNewWords() {
        when(repository.findDueWords(eq(STUDENT_ID), any(Instant.class), eq(3)))
                .thenReturn(List.of(dueRow()));
        when(repository.findNewWords(STUDENT_ID, 2)).thenReturn(List.of(
                newRow(NEW_WORD_ID, "benefit", "B2"),
                newRow(SECOND_NEW_WORD_ID, "climate", "B1")));
        when(repository.countDue(eq(STUDENT_ID), any(Instant.class))).thenReturn(4);
        when(repository.countNew(STUDENT_ID)).thenReturn(10);
        when(repository.countStarted(STUDENT_ID)).thenReturn(2);

        VocabularyTodayDataDto data = service.getToday("3");

        assertThat(data.items()).hasSize(3);
        assertThat(data.items()).extracting(VocabularyItemDto::word)
                .containsExactly("sustainable", "benefit", "climate");
        assertThat(data.items()).extracting(VocabularyItemDto::dueNow)
                .containsExactly(true, false, false);
        assertThat(data.items().get(0).stage()).isEqualTo(2);
        assertThat(data.items().get(0).wordId()).isEqualTo(DUE_WORD_ID.toString());
        assertThat(data.items().get(1).stage()).isEqualTo(0);
        assertThat(data.items().get(1).wordId()).isEqualTo(NEW_WORD_ID.toString());
        assertThat(data.dueCount()).isEqualTo(4);
        assertThat(data.newCount()).isEqualTo(10);
        assertThat(data.learnedCount()).isEqualTo(2);
        verify(repository).findNewWords(STUDENT_ID, 2);
    }

    @Test
    @DisplayName("today does not query new words when due words already fill the limit")
    void todaySkipsNewWordsWhenDueWordsFillLimit() {
        when(repository.findDueWords(eq(STUDENT_ID), any(Instant.class), eq(1)))
                .thenReturn(List.of(dueRow()));
        when(repository.countDue(eq(STUDENT_ID), any(Instant.class))).thenReturn(1);
        when(repository.countNew(STUDENT_ID)).thenReturn(5);
        when(repository.countStarted(STUDENT_ID)).thenReturn(1);

        VocabularyTodayDataDto data = service.getToday("1");

        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).dueNow()).isTrue();
        verify(repository, never()).findNewWords(any(), anyInt());
    }

    @Test
    @DisplayName("today defaults to 20 cards and rejects a non-numeric limit")
    void todayValidatesLimit() {
        when(repository.findDueWords(eq(STUDENT_ID), any(Instant.class), eq(20)))
                .thenReturn(List.of());
        when(repository.findNewWords(STUDENT_ID, 20)).thenReturn(List.of());
        when(repository.countDue(eq(STUDENT_ID), any(Instant.class))).thenReturn(0);
        when(repository.countNew(STUDENT_ID)).thenReturn(0);
        when(repository.countStarted(STUDENT_ID)).thenReturn(0);

        VocabularyTodayDataDto data = service.getToday(null);

        assertThat(data.items()).isEmpty();
        verify(repository).findDueWords(eq(STUDENT_ID), any(Instant.class), eq(20));
        verify(repository).findNewWords(STUDENT_ID, 20);

        assertThatThrownBy(() -> service.getToday("abc"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("limit"));
        assertThatThrownBy(() -> service.getToday("0"))
                .isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("review KNOWN on a new word creates progress at stage 1 scheduled one day later")
    void reviewKnownCreatesProgressAtStageOne() {
        Instant before = Instant.now().minusSeconds(1);
        when(repository.findWord(NEW_WORD_ID)).thenReturn(Optional.of(wordRow(NEW_WORD_ID, "benefit", "B2")));
        when(repository.findProgress(STUDENT_ID, NEW_WORD_ID)).thenReturn(Optional.empty());

        VocabularyReviewDataDto data = service.reviewWord(
                NEW_WORD_ID.toString(), new VocabularyReviewRequest("KNOWN"));
        Instant after = Instant.now().plusSeconds(1);

        ArgumentCaptor<VocabularyProgressRow> captor = ArgumentCaptor.forClass(VocabularyProgressRow.class);
        verify(repository).upsertProgress(captor.capture());
        VocabularyProgressRow saved = captor.getValue();
        assertThat(saved.userId()).isEqualTo(STUDENT_ID);
        assertThat(saved.wordId()).isEqualTo(NEW_WORD_ID);
        assertThat(saved.stage()).isEqualTo(1);
        assertThat(saved.correctCount()).isEqualTo(1);
        assertThat(saved.wrongCount()).isEqualTo(0);
        assertThat(saved.lastResult()).isEqualTo("KNOWN");
        assertThat(saved.createdAt()).isEqualTo(saved.updatedAt());
        assertThat(saved.nextReviewAt())
                .isBetween(before.plus(Duration.ofDays(1)), after.plus(Duration.ofDays(1)));
        assertThat(data.wordId()).isEqualTo(NEW_WORD_ID.toString());
        assertThat(data.stage()).isEqualTo(1);
        assertThat(data.correctCount()).isEqualTo(1);
        assertThat(data.wrongCount()).isEqualTo(0);
        assertThat(data.nextReviewAt()).endsWith("Z");
    }

    @Test
    @DisplayName("review UNSURE keeps stage, counts as wrong and schedules 10 minutes later")
    void reviewUnsureKeepsStage() {
        Instant before = Instant.now().minusSeconds(1);
        when(repository.findWord(DUE_WORD_ID)).thenReturn(Optional.of(wordRow(DUE_WORD_ID, "sustainable", "B2")));
        when(repository.findProgress(STUDENT_ID, DUE_WORD_ID)).thenReturn(Optional.of(progress(
                DUE_WORD_ID, 2, 3, 1, "KNOWN", Instant.parse("2026-12-20T08:00:00Z"))));

        VocabularyReviewDataDto data = service.reviewWord(
                DUE_WORD_ID.toString(), new VocabularyReviewRequest("UNSURE"));
        Instant after = Instant.now().plusSeconds(1);

        ArgumentCaptor<VocabularyProgressRow> captor = ArgumentCaptor.forClass(VocabularyProgressRow.class);
        verify(repository).upsertProgress(captor.capture());
        VocabularyProgressRow saved = captor.getValue();
        assertThat(saved.id()).isEqualTo(EXISTING_PROGRESS_ID);
        assertThat(saved.stage()).isEqualTo(2);
        assertThat(saved.correctCount()).isEqualTo(3);
        assertThat(saved.wrongCount()).isEqualTo(2);
        assertThat(saved.lastResult()).isEqualTo("UNSURE");
        assertThat(saved.createdAt()).isEqualTo(Instant.parse("2026-12-20T08:00:00Z"));
        assertThat(saved.nextReviewAt())
                .isBetween(before.plus(Duration.ofMinutes(10)), after.plus(Duration.ofMinutes(10)));
        assertThat(data.stage()).isEqualTo(2);
        assertThat(data.wrongCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("review FORGOT resets stage to 0, counts as wrong and schedules 10 minutes later")
    void reviewForgotResetsStage() {
        Instant before = Instant.now().minusSeconds(1);
        when(repository.findWord(DUE_WORD_ID)).thenReturn(Optional.of(wordRow(DUE_WORD_ID, "sustainable", "B2")));
        when(repository.findProgress(STUDENT_ID, DUE_WORD_ID)).thenReturn(Optional.of(progress(
                DUE_WORD_ID, 4, 3, 1, "KNOWN", Instant.parse("2026-12-20T08:00:00Z"))));

        VocabularyReviewDataDto data = service.reviewWord(
                DUE_WORD_ID.toString(), new VocabularyReviewRequest("FORGOT"));
        Instant after = Instant.now().plusSeconds(1);

        ArgumentCaptor<VocabularyProgressRow> captor = ArgumentCaptor.forClass(VocabularyProgressRow.class);
        verify(repository).upsertProgress(captor.capture());
        VocabularyProgressRow saved = captor.getValue();
        assertThat(saved.stage()).isEqualTo(0);
        assertThat(saved.correctCount()).isEqualTo(3);
        assertThat(saved.wrongCount()).isEqualTo(2);
        assertThat(saved.lastResult()).isEqualTo("FORGOT");
        assertThat(saved.nextReviewAt())
                .isBetween(before.plus(Duration.ofMinutes(10)), after.plus(Duration.ofMinutes(10)));
        assertThat(data.stage()).isEqualTo(0);
    }

    @Test
    @DisplayName("review rejects an unknown result and an unknown word")
    void reviewValidatesResultAndWord() {
        assertThatThrownBy(() -> service.reviewWord(
                NEW_WORD_ID.toString(), new VocabularyReviewRequest("MAYBE")))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("result"));

        when(repository.findWord(NEW_WORD_ID)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.reviewWord(
                NEW_WORD_ID.toString(), new VocabularyReviewRequest("KNOWN")))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.WORD_NOT_FOUND));
        verify(repository, never()).upsertProgress(any());
    }

    @Test
    @DisplayName("progress maps the repository counters and scopes due count to the learner")
    void progressMapsCounters() {
        when(repository.countTotalWords()).thenReturn(60);
        when(repository.countLearning(STUDENT_ID)).thenReturn(5);
        when(repository.countMastered(STUDENT_ID)).thenReturn(2);
        when(repository.countDue(eq(STUDENT_ID), any(Instant.class))).thenReturn(3);
        when(repository.countTodayReviewed(eq(STUDENT_ID), any(Instant.class), any(Instant.class)))
                .thenReturn(4);

        VocabularyProgressDataDto data = service.getProgress();

        assertThat(data.totalWords()).isEqualTo(60);
        assertThat(data.learningCount()).isEqualTo(5);
        assertThat(data.masteredCount()).isEqualTo(2);
        assertThat(data.dueCount()).isEqualTo(3);
        assertThat(data.todayReviewedCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("an ADMIN token cannot use the student vocabulary API")
    void rejectsAdminCaller() {
        authenticate(UserRole.ADMIN);

        assertThatThrownBy(() -> service.getToday(null)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(service::getProgress).isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).findDueWords(any(), any(), anyInt());
    }

    // --- fixtures ---

    private static VocabularyTodayRow dueRow() {
        return new VocabularyTodayRow(
                DUE_WORD_ID,
                "sustainable",
                "/səˈsteɪnəbl/",
                "adj.",
                "可持续的",
                "able to continue without exhausting resources",
                "We need sustainable energy sources.",
                "我们需要可持续的能源。",
                "environment,writing",
                "B2",
                2,
                Instant.parse("2026-12-23T08:00:00Z"));
    }

    private static VocabularyTodayRow newRow(UUID id, String word, String level) {
        return new VocabularyTodayRow(
                id,
                word,
                "/ˈbenɪfɪt/",
                "n.",
                "益处",
                "an advantage or profit",
                "Regular exercise has many benefits.",
                "规律运动有很多益处。",
                "health",
                level,
                0,
                null);
    }

    private static VocabularyWordRow wordRow(UUID id, String word, String level) {
        return new VocabularyWordRow(
                id,
                word,
                "/ˈbenɪfɪt/",
                "n.",
                "益处",
                "an advantage or profit",
                "Regular exercise has many benefits.",
                "规律运动有很多益处。",
                "health",
                level,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static VocabularyProgressRow progress(
            UUID wordId,
            int stage,
            int correctCount,
            int wrongCount,
            String lastResult,
            Instant createdAt
    ) {
        return new VocabularyProgressRow(
                EXISTING_PROGRESS_ID,
                STUDENT_ID,
                wordId,
                stage,
                Instant.parse("2026-12-23T08:00:00Z"),
                correctCount,
                wrongCount,
                lastResult,
                createdAt,
                createdAt);
    }

    private static void authenticate(UserRole role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", STUDENT_ID.toString())
                .claim("role", role.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(role)))));
    }
}
