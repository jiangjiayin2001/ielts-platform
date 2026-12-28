package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.FsrsState;
import com.ielts.platform.business.vocabulary.domain.VocabularyDistractorRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyErrorCodes;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyReviewRow;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStateCountRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStudyWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTopicStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyAnswerDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyAnswerRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyLibraryDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyStatsDataDto;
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
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Service rules of T57: queue ordering, FSRS answer persistence, stats, settings and library. */
class VocabularyStudyServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID DUE_WORD_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID NEW_WORD_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID EXISTING_REVIEW_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID BOOK_ID = UUID.fromString("55555555-5555-4555-8555-555555555555");

    private VocabularyRepository repository;
    private VocabularyStudyService service;

    @BeforeEach
    void setUp() {
        repository = mock(VocabularyRepository.class);
        service = new VocabularyStudyService(repository);
        // 默认词书里有词，队列才可能生成任务；空词书场景由具体用例覆盖。
        when(repository.countWordsInBooks(any())).thenReturn(100);
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("queue returns due reviews first, then new words within the daily quota")
    void queueReturnsDueThenNew() {
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(15, 0.9)));
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("UTC");
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_ID));
        when(repository.countBookDayProgress(eq(STUDENT_ID), eq(BOOK_ID), any(), any(), any()))
                .thenReturn(2);
        when(repository.findDueReviewWordsInBooks(eq(STUDENT_ID), any(), any(), eq(3), anyBoolean()))
                .thenReturn(List.of(
                        studyRow(DUE_WORD_ID, "sustainable", "REVIEW", 4.0,
                                Instant.now().minusSeconds(60))));
        when(repository.findNewStudyWordsInBooks(
                eq(STUDENT_ID), any(), eq(2), any())).thenReturn(List.of(
                studyRow(NEW_WORD_ID, "benefit", null, null, null)));
        when(repository.findDistractors(eq(DUE_WORD_ID), any(), any(), eq(3)))
                .thenReturn(distractors());
        when(repository.findDistractors(eq(NEW_WORD_ID), any(), any(), eq(3)))
                .thenReturn(distractors());
        when(repository.findTagNamesByWordIds(any()))
                .thenReturn(Map.of(DUE_WORD_ID, List.of("社会")));

        VocabularyQueueDataDto data = service.getQueue("3", null);

        assertThat(data.source()).isEqualTo("MIXED");
        assertThat(data.dueCount()).isEqualTo(1);
        assertThat(data.newCount()).isEqualTo(1);
        assertThat(data.dailyNewLimit()).isEqualTo(15);
        assertThat(data.dailyReviewLimit()).isEqualTo(200);
        assertThat(data.newDoneToday()).isEqualTo(2);
        assertThat(data.items()).hasSize(2);
        assertThat(data.items().get(0).word()).isEqualTo("sustainable");
        assertThat(data.items().get(0).isNew()).isFalse();
        assertThat(data.items().get(0).topicLabel()).isEqualTo("社会");
        assertThat(data.items().get(0).distractors()).hasSize(3);
        assertThat(data.items().get(1).word()).isEqualTo("benefit");
        assertThat(data.items().get(1).isNew()).isTrue();
        verify(repository).findNewStudyWordsInBooks(
                eq(STUDENT_ID), eq(List.of(BOOK_ID)), eq(2), eq("ALL"));
    }

    @Test
    @DisplayName("queue refuses to start when the learner has not selected any word book")
    void queueRequiresSelectedBook() {
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.empty());
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> service.getQueue(null, null))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> {
                    VocabularyException vocabulary = (VocabularyException) ex;
                    assertThat(vocabulary.code())
                            .isEqualTo(VocabularyErrorCodes.BOOK_REQUIRED);
                    assertThat(vocabulary.status().value()).isEqualTo(409);
                });
        verify(repository, never()).findNewStudyWordsInBooks(any(), any(), anyInt(), any());
        verify(repository, never()).findDueReviewWordsInBooks(
                any(), any(), any(), anyInt(), anyBoolean());
    }

    @Test
    @DisplayName("queue refuses to generate tasks when the selected book has no word")
    void queueRequiresNonEmptyBook() {
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.empty());
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_ID));
        when(repository.countWordsInBooks(List.of(BOOK_ID))).thenReturn(0);

        assertThatThrownBy(() -> service.getQueue(null, null))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> {
                    VocabularyException vocabulary = (VocabularyException) ex;
                    assertThat(vocabulary.code()).isEqualTo(VocabularyErrorCodes.BOOK_EMPTY);
                    assertThat(vocabulary.status().value()).isEqualTo(409);
                });
        // 空词书不能"安静返回空队列"，也不能去查新词/复习。
        verify(repository, never()).findNewStudyWordsInBooks(any(), any(), anyInt(), any());
        verify(repository, never()).findDueReviewWordsInBooks(
                any(), any(), any(), anyInt(), anyBoolean());
    }

    @Test
    @DisplayName("queue stops adding new words once the daily new quota is used up but still reviews")
    void queueRespectsDailyNewQuota() {
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(15, 0.9)));
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("UTC");
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_ID));
        // 新词 15 个已学满，复习一个都没做
        when(repository.countBookDayProgress(eq(STUDENT_ID), eq(BOOK_ID), eq("NEW"), any(), any()))
                .thenReturn(15);
        when(repository.countBookDayProgress(
                eq(STUDENT_ID), eq(BOOK_ID), eq("REVIEW"), any(), any())).thenReturn(0);
        when(repository.findDueReviewWordsInBooks(eq(STUDENT_ID), any(), any(), eq(20), anyBoolean()))
                .thenReturn(List.of());

        VocabularyQueueDataDto data = service.getQueue(null, null);

        assertThat(data.newCount()).isZero();
        assertThat(data.source()).isEqualTo("NEW");
        verify(repository, never()).findNewStudyWordsInBooks(any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("queue mode=REVIEW only generates reviews, mode=NEW only generates new words")
    void queueModeSplitsSources() {
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(20, 0.9)));
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("UTC");
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_ID));
        when(repository.countBookDayProgress(any(), any(), any(), any(), any())).thenReturn(0);
        when(repository.findDueReviewWordsInBooks(any(), any(), any(), eq(20), anyBoolean()))
                .thenReturn(List.of());
        when(repository.findNewStudyWordsInBooks(any(), any(), eq(20), any()))
                .thenReturn(List.of(studyRow(NEW_WORD_ID, "benefit", null, null, null)));
        when(repository.findDistractors(any(), any(), any(), anyInt())).thenReturn(distractors());
        when(repository.findTagNamesByWordIds(any())).thenReturn(Map.of());

        VocabularyQueueDataDto reviewOnly = service.getQueue(null, "REVIEW");
        assertThat(reviewOnly.items()).isEmpty();
        assertThat(reviewOnly.newCount()).isZero();
        // 显式要复习时来源必须是 REVIEW，不能因为今天没到期词就谎报成 NEW。
        assertThat(reviewOnly.source()).isEqualTo("REVIEW");
        verify(repository, never()).findNewStudyWordsInBooks(any(), any(), anyInt(), any());

        VocabularyQueueDataDto newOnly = service.getQueue(null, "NEW");
        assertThat(newOnly.newCount()).isEqualTo(1);
        assertThat(newOnly.items()).hasSize(1);
        assertThat(newOnly.source()).isEqualTo("NEW");
    }

    @Test
    @DisplayName("review queue samples learned words and reports today's due count")
    void reviewQueueSamplesLearnedWords() {
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("UTC");
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_ID));
        when(repository.findReviewWords(eq(STUDENT_ID), any(), any(), anyLong(), eq(10)))
                .thenReturn(List.of(
                        studyRow(DUE_WORD_ID, "sustainable", "REVIEW", 4.0,
                                Instant.now().minusSeconds(60)),
                        studyRow(NEW_WORD_ID, "benefit", "RELEARNING", 1.2,
                                Instant.now().plusSeconds(3600))));
        when(repository.countReviews(STUDENT_ID)).thenReturn(42);
        when(repository.countDueReviews(eq(STUDENT_ID), any())).thenReturn(7);
        when(repository.findFavoritedWordIds(eq(STUDENT_ID), any())).thenReturn(java.util.Set.of(NEW_WORD_ID));
        when(repository.findDistractors(eq(DUE_WORD_ID), any(), any(), eq(3))).thenReturn(distractors());
        when(repository.findDistractors(eq(NEW_WORD_ID), any(), any(), eq(3))).thenReturn(distractors());

        VocabularyReviewQueueDataDto data = service.getReviewQueue("10");

        assertThat(data.learnedCount()).isEqualTo(42);
        assertThat(data.dueCount()).isEqualTo(7);
        assertThat(data.items()).hasSize(2);
        assertThat(data.items().get(0).word()).isEqualTo("sustainable");
        // 复习的都是学过的词，不显示「新词」标记
        assertThat(data.items()).allMatch(item -> !item.isNew());
        assertThat(data.items().get(1).favorited()).isTrue();
        // 种子按天固定，同一天多次打开顺序一致；抽词只在已选词书范围内
        long seed = LocalDate.now(ZoneOffset.UTC).toEpochDay();
        verify(repository).findReviewWords(
                eq(STUDENT_ID), eq(List.of(BOOK_ID)), any(), eq(seed), eq(10));
    }

    @Test
    @DisplayName("answer writes the FSRS result, persists the next due instant and returns it")
    void answerWritesFsrsState() {
        Instant before = Instant.now().minusSeconds(1);
        when(repository.findWord(NEW_WORD_ID))
                .thenReturn(Optional.of(wordRow(NEW_WORD_ID, "benefit")));
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(15, 0.9)));
        when(repository.findReview(STUDENT_ID, NEW_WORD_ID)).thenReturn(Optional.empty());

        VocabularyAnswerDataDto data = service.answer(new VocabularyAnswerRequest(
                NEW_WORD_ID.toString(), "GOOD", "MEANING_CHOICE", 3200));
        Instant after = Instant.now().plusSeconds(1);

        ArgumentCaptor<VocabularyReviewRow> captor =
                ArgumentCaptor.forClass(VocabularyReviewRow.class);
        verify(repository).upsertReview(captor.capture());
        VocabularyReviewRow saved = captor.getValue();
        assertThat(saved.userId()).isEqualTo(STUDENT_ID);
        assertThat(saved.wordId()).isEqualTo(NEW_WORD_ID);
        assertThat(saved.state()).isEqualTo(FsrsState.LEARNING);
        assertThat(saved.stability()).isCloseTo(3.173, within(1e-6));
        assertThat(saved.reps()).isEqualTo(1);
        assertThat(saved.lapses()).isZero();
        assertThat(saved.wrongCount()).isZero();
        assertThat(saved.lastReviewAt()).isEqualTo(saved.updatedAt());
        assertThat(saved.dueAt()).isBetween(
                before.plus(Duration.ofDays(3)), after.plus(Duration.ofDays(3)));
        assertThat(data.state()).isEqualTo(FsrsState.LEARNING);
        assertThat(data.intervalDays()).isEqualTo(3);
        assertThat(data.dueAt()).endsWith("Z");
    }

    @Test
    @DisplayName("answer AGAIN on a brand-new word counts one wrong answer even though FSRS lapses stays zero")
    void answerAgainOnNewWordIncrementsWrongCount() {
        when(repository.findWord(NEW_WORD_ID))
                .thenReturn(Optional.of(wordRow(NEW_WORD_ID, "benefit")));
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(15, 0.9)));
        when(repository.findReview(STUDENT_ID, NEW_WORD_ID)).thenReturn(Optional.empty());

        service.answer(new VocabularyAnswerRequest(
                NEW_WORD_ID.toString(), "AGAIN", "MEANING_CHOICE", 1200));

        ArgumentCaptor<VocabularyReviewRow> captor =
                ArgumentCaptor.forClass(VocabularyReviewRow.class);
        verify(repository).upsertReview(captor.capture());
        VocabularyReviewRow saved = captor.getValue();
        assertThat(saved.lapses()).isZero();
        assertThat(saved.wrongCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("answer AGAIN on a review row increments lapses and schedules the same day")
    void answerAgainUpdatesLapsesAndDueNow() {
        when(repository.findWord(DUE_WORD_ID))
                .thenReturn(Optional.of(wordRow(DUE_WORD_ID, "sustainable")));
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(15, 0.9)));
        when(repository.findReview(STUDENT_ID, DUE_WORD_ID)).thenReturn(Optional.of(
                new VocabularyReviewRow(
                        EXISTING_REVIEW_ID,
                        STUDENT_ID,
                        DUE_WORD_ID,
                        FsrsState.REVIEW,
                        10.0,
                        5.0,
                        4,
                        0,
                        1,
                        1,
                        Instant.parse("2026-12-05T00:00:00Z"),
                        Instant.now().minus(Duration.ofDays(2)),
                        Instant.now().minus(Duration.ofHours(1)),
                        Instant.parse("2026-12-01T00:00:00Z"),
                        Instant.parse("2026-12-20T00:00:00Z"))));

        VocabularyAnswerDataDto data = service.answer(new VocabularyAnswerRequest(
                DUE_WORD_ID.toString(), "AGAIN", "FLASHCARD", 1000));

        ArgumentCaptor<VocabularyReviewRow> captor =
                ArgumentCaptor.forClass(VocabularyReviewRow.class);
        verify(repository).upsertReview(captor.capture());
        VocabularyReviewRow saved = captor.getValue();
        assertThat(saved.id()).isEqualTo(EXISTING_REVIEW_ID);
        assertThat(saved.state()).isEqualTo(FsrsState.RELEARNING);
        assertThat(saved.lapses()).isEqualTo(1);
        assertThat(saved.wrongCount()).isEqualTo(2);
        assertThat(saved.correctStreak()).isZero();
        assertThat(saved.lastWrongAt()).isEqualTo(saved.updatedAt());
        assertThat(saved.reps()).isEqualTo(5);
        assertThat(saved.stability()).isLessThan(10.0);
        assertThat(saved.dueAt()).isEqualTo(saved.updatedAt());
        assertThat(saved.createdAt()).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
        assertThat(data.intervalDays()).isZero();
        assertThat(data.state()).isEqualTo(FsrsState.RELEARNING);
    }

    @Test
    @DisplayName("answer rejects an unknown word with 404 VOCABULARY_WORD_NOT_FOUND")
    void answerUnknownWordReturns404() {
        when(repository.findWord(NEW_WORD_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.answer(new VocabularyAnswerRequest(
                NEW_WORD_ID.toString(), "GOOD", "MEANING_CHOICE", 100)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.STUDY_WORD_NOT_FOUND));
        verify(repository, never()).upsertReview(any());
    }

    @Test
    @DisplayName("answer rejects an invalid rating with VOCABULARY_RATING_INVALID and a bad mode with VOCABULARY_STUDY_MODE_INVALID")
    void answerInvalidRatingOrModeReturns400() {
        assertThatThrownBy(() -> service.answer(new VocabularyAnswerRequest(
                NEW_WORD_ID.toString(), "MAYBE", "MEANING_CHOICE", 100)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> {
                    VocabularyException vocabulary = (VocabularyException) ex;
                    assertThat(vocabulary.status().value()).isEqualTo(400);
                    assertThat(vocabulary.code())
                            .isEqualTo(VocabularyErrorCodes.RATING_INVALID);
                });

        assertThatThrownBy(() -> service.answer(new VocabularyAnswerRequest(
                NEW_WORD_ID.toString(), "GOOD", "TELEPATHY", 100)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.STUDY_MODE_INVALID));
        verify(repository, never()).findWord(any());
    }

    @Test
    @DisplayName("stats counts mastered as REVIEW with stability >= 21 and computes the streak")
    void statsComputesMasteryAndStreak() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant todayNoon = today.atTime(12, 0).toInstant(ZoneOffset.UTC);
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(20, 0.85)));
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("UTC");
        when(repository.findSelectedBookIds(STUDENT_ID)).thenReturn(List.of(BOOK_ID));
        when(repository.findEffectiveBookId(STUDENT_ID)).thenReturn(Optional.of(BOOK_ID));
        when(repository.countWordsInBooks(List.of(BOOK_ID))).thenReturn(100);
        when(repository.countLearnedInBooks(STUDENT_ID, List.of(BOOK_ID))).thenReturn(10);
        when(repository.countMasteredInBooks(STUDENT_ID, List.of(BOOK_ID))).thenReturn(4);
        when(repository.countDueReviewsInBooks(eq(STUDENT_ID), any(), any())).thenReturn(3);
        when(repository.countLearnedBetween(eq(STUDENT_ID), any(), any(), any())).thenReturn(2);
        when(repository.countReviewsByState(STUDENT_ID, List.of(BOOK_ID))).thenReturn(List.of(
                new VocabularyStateCountRow("LEARNING", 2),
                new VocabularyStateCountRow("REVIEW", 8)));
        when(repository.countTopicStats(STUDENT_ID, List.of(BOOK_ID))).thenReturn(List.of(
                new VocabularyTopicStatRow("社会", 20, 5),
                new VocabularyTopicStatRow("环境", 12, 3)));
        when(repository.findLastReviewTimes(STUDENT_ID)).thenReturn(List.of(
                todayNoon,
                todayNoon.minus(Duration.ofDays(1)),
                todayNoon.minus(Duration.ofDays(2))));

        VocabularyStatsDataDto data = service.getStats();

        assertThat(data.totalWords()).isEqualTo(100);
        assertThat(data.learned()).isEqualTo(10);
        assertThat(data.mastered()).isEqualTo(4);
        assertThat(data.dueToday()).isEqualTo(3);
        assertThat(data.newToday()).isEqualTo(2);
        assertThat(data.streakDays()).isEqualTo(3);
        assertThat(data.newPerDay()).isEqualTo(20);
        assertThat(data.targetRetention()).isEqualTo(0.85);
        assertThat(data.byState().newCount()).isEqualTo(90);
        assertThat(data.byState().learning()).isEqualTo(2);
        assertThat(data.byState().review()).isEqualTo(8);
        assertThat(data.byState().relearning()).isZero();
        assertThat(data.byTopic()).hasSize(2);
        assertThat(data.byTopic().get(0).topic()).isEqualTo("社会");
        assertThat(data.byTopic().get(0).label()).isEqualTo("社会");
        assertThat(data.byTopic().get(0).total()).isEqualTo(20);
        assertThat(data.byTopic().get(0).mastered()).isEqualTo(5);
        assertThat(data.heatmap()).hasSize(30);
        assertThat(data.heatmap().get(29).date()).isEqualTo(today.toString());
        assertThat(data.heatmap().get(29).count()).isEqualTo(1);
        assertThat(data.heatmap().get(28).count()).isEqualTo(1);
    }

    @Test
    @DisplayName("settings validates the new-word quota and allowed target retentions")
    void settingsValidateBoundaries() {
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.of(settings(15, 0.9)));

        assertThatThrownBy(() -> service.updateSettings(
                new VocabularySettingsRequest(4, 0.9, null, null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.PLAN_INVALID));
        assertThatThrownBy(() -> service.updateSettings(
                new VocabularySettingsRequest(201, 0.9, null, null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.PLAN_INVALID));
        assertThatThrownBy(() -> service.updateSettings(
                new VocabularySettingsRequest(20, 0.75, null, null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.PLAN_INVALID));
        assertThatThrownBy(() -> service.updateSettings(
                new VocabularySettingsRequest(20, 0.9, 10, null, null, null)))
                .isInstanceOf(VocabularyException.class);
        assertThatThrownBy(() -> service.updateSettings(
                new VocabularySettingsRequest(20, 0.9, null, null, null, "SOME")))
                .isInstanceOf(VocabularyException.class);

        VocabularySettingsDto saved = service.updateSettings(
                new VocabularySettingsRequest(5, 0.85, 50, false, true, "UNLEARNED"));

        assertThat(saved.newPerDay()).isEqualTo(5);
        assertThat(saved.reviewPerDay()).isEqualTo(50);
        assertThat(saved.targetRetention()).isEqualTo(0.85);
        assertThat(saved.listenEnabled()).isFalse();
        assertThat(saved.studyScope()).isEqualTo("UNLEARNED");
        ArgumentCaptor<VocabularySettingsRow> captor =
                ArgumentCaptor.forClass(VocabularySettingsRow.class);
        verify(repository).upsertSettings(captor.capture());
        assertThat(captor.getValue().userId()).isEqualTo(STUDENT_ID);
        assertThat(captor.getValue().newPerDay()).isEqualTo(5);
        assertThat(captor.getValue().reviewPerDay()).isEqualTo(50);
        assertThat(captor.getValue().targetRetention()).isEqualTo(0.85);

        when(repository.findSettings(STUDENT_ID))
                .thenReturn(Optional.of(settings(5, 0.85)));
        VocabularySettingsDto loaded = service.getSettings();
        assertThat(loaded.newPerDay()).isEqualTo(5);
        assertThat(loaded.targetRetention()).isEqualTo(0.85);
    }

    @Test
    @DisplayName("settings without a selected book returns BOOK_REQUIRED instead of inventing one")
    void settingsRequireSelectedBook() {
        when(repository.findSettings(STUDENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateSettings(
                new VocabularySettingsRequest(20, 0.9, null, null, null, null)))
                .isInstanceOf(VocabularyException.class)
                .satisfies(ex -> assertThat(((VocabularyException) ex).code())
                        .isEqualTo(VocabularyErrorCodes.BOOK_REQUIRED));
        verify(repository, never()).upsertSettings(any());
    }

    @Test
    @DisplayName("library returns paginated items with mastery state and validates filters")
    void libraryReturnsPagedItems() {
        when(repository.countLibraryWords(null, "社会", "B2", null)).thenReturn(1L);
        when(repository.findLibraryWords(null, "社会", "B2", STUDENT_ID, null, 20, 0L))
                .thenReturn(List.of(studyRow(
                        DUE_WORD_ID, "sustainable", "REVIEW", 25.0,
                        Instant.parse("2026-12-25T00:00:00Z"))));
        when(repository.findTagNamesByWordIds(any()))
                .thenReturn(Map.of(DUE_WORD_ID, List.of("社会", "写作")));

        VocabularyLibraryDataDto data = service.getLibrary("社会", "B2", null, null, null);

        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).state()).isEqualTo("REVIEW");
        assertThat(data.items().get(0).mastered()).isTrue();
        assertThat(data.items().get(0).topicLabel()).isEqualTo("社会");
        assertThat(data.items().get(0).tags()).containsExactly("社会", "写作");
        assertThat(data.page().page()).isZero();
        assertThat(data.page().size()).isEqualTo(20);
        assertThat(data.page().totalElements()).isEqualTo(1);
        assertThat(data.page().totalPages()).isEqualTo(1);

        assertThatThrownBy(() -> service.getLibrary("标签".repeat(21), null, null, null, null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("tag"));
        assertThatThrownBy(() -> service.getLibrary(null, "Z9", null, null, null))
                .isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("an ADMIN token cannot call the study service")
    void rejectsAdminCaller() {
        authenticate(UserRole.ADMIN);

        assertThatThrownBy(() -> service.getQueue(null, null))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(service::getStats)
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(service::getSettings)
                .isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).findDueReviewWords(any(), any(), anyInt());
    }

    // --- fixtures ---

    private static VocabularySettingsRow settings(int newPerDay, double retention) {
        return new VocabularySettingsRow(
                STUDENT_ID,
                BOOK_ID,
                newPerDay,
                200,
                retention,
                true,
                true,
                VocabularySettingsRow.SCOPE_ALL,
                true,
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-01T00:00:00Z"));
    }

    private static VocabularyWordRow wordRow(UUID id, String word) {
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
                "B2",
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z"));
    }

    private static VocabularyStudyWordRow studyRow(
            UUID wordId,
            String word,
            String state,
            Double stability,
            Instant dueAt
    ) {
        return new VocabularyStudyWordRow(
                wordId,
                word,
                "/səˈsteɪnəbl/",
                "/səˈsteɪnəbl/",
                "adj.",
                "可持续的",
                "able to continue without exhausting resources",
                "We need sustainable energy sources.",
                "我们需要可持续的能源。",
                "SOCIETY",
                "B2",
                "sustainable growth",
                null,
                null,
                null,
                state,
                stability,
                dueAt);
    }

    private static List<VocabularyDistractorRow> distractors() {
        return List.of(
                new VocabularyDistractorRow(
                        UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"), "climate", "气候"),
                new VocabularyDistractorRow(
                        UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"), "society", "社会"),
                new VocabularyDistractorRow(
                        UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc"), "economy", "经济"));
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
