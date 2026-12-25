package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerStatsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyDistractorRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeBriefRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyPeriodTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWeakTagRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyDiagnosisDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportDataDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyInsightRepository;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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

/** Service rules of V33: mistake book, weak-word diagnosis, weekly / monthly report. */
class VocabularyInsightServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID WORD_A = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID WORD_B = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID OTHER_WORD = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private VocabularyInsightRepository insightRepository;
    private VocabularyRepository vocabularyRepository;
    private VocabularyInsightService service;

    @BeforeEach
    void setUp() {
        insightRepository = mock(VocabularyInsightRepository.class);
        vocabularyRepository = mock(VocabularyRepository.class);
        service = new VocabularyInsightService(insightRepository, vocabularyRepository);
        when(vocabularyRepository.findUserTimezone(STUDENT_ID)).thenReturn("Asia/Shanghai");
        when(vocabularyRepository.findTagNamesByWordIds(any())).thenReturn(Map.of());
        when(vocabularyRepository.findFavoritedWordIds(any(), any())).thenReturn(Set.of());
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("mistake book maps word metadata, wrong counts and cleared totals")
    void mistakesListMapsRows() {
        when(insightRepository.findMistakeWords(STUDENT_ID, 200)).thenReturn(List.of(
                mistakeRow(WORD_A, "benefit", 3, 0),
                mistakeRow(WORD_B, "sustain", 1, 1)));
        when(insightRepository.countMistakeWords(STUDENT_ID)).thenReturn(2);
        when(insightRepository.countClearedMistakeWords(STUDENT_ID)).thenReturn(4);
        when(vocabularyRepository.findFavoritedWordIds(eq(STUDENT_ID), any())).thenReturn(Set.of(WORD_A));
        when(vocabularyRepository.findTagNamesByWordIds(any()))
                .thenReturn(Map.of(WORD_A, List.of("教育", "健康")));

        VocabularyMistakeListDataDto data = service.getMistakes(null);

        assertThat(data.total()).isEqualTo(2);
        assertThat(data.clearedCount()).isEqualTo(4);
        assertThat(data.items()).hasSize(2);
        assertThat(data.items().get(0).word()).isEqualTo("benefit");
        assertThat(data.items().get(0).wrongCount()).isEqualTo(3);
        assertThat(data.items().get(0).favorited()).isTrue();
        assertThat(data.items().get(0).tags()).containsExactly("教育", "健康");
        assertThat(data.items().get(0).phonetic()).isEqualTo("/ˈbenɪfɪt/");
        assertThat(data.items().get(0).lastWrongAt()).isNotBlank();
        assertThat(data.items().get(1).favorited()).isFalse();
        assertThat(data.items().get(1).mastered()).isFalse();
    }

    @Test
    @DisplayName("mistake queue turns active mistakes into study cards with distractors")
    void mistakeQueueBuildsStudyItems() {
        when(insightRepository.findMistakeWords(STUDENT_ID, 20))
                .thenReturn(List.of(mistakeRow(WORD_A, "benefit", 2, 0)));
        when(insightRepository.countMistakeWords(STUDENT_ID)).thenReturn(1);
        when(insightRepository.countClearedMistakeWords(STUDENT_ID)).thenReturn(0);
        when(vocabularyRepository.findDistractors(eq(WORD_A), any(), any(), eq(3)))
                .thenReturn(List.of(new VocabularyDistractorRow(OTHER_WORD, "climate", "气候")));

        VocabularyMistakeQueueDataDto data = service.getMistakeQueue(null);

        assertThat(data.total()).isEqualTo(1);
        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).word()).isEqualTo("benefit");
        assertThat(data.items().get(0).isNew()).isFalse();
        assertThat(data.items().get(0).distractors())
                .extracting("word")
                .containsExactly("climate");
        assertThat(data.items().get(0).topicLabel()).isEqualTo("未分类");
    }

    @Test
    @DisplayName("diagnosis keeps only weak tags, sorts by wrong answers and reports 30-day accuracy")
    void diagnosisAggregatesWeakTags() {
        Instant today = LocalDate.ofInstant(Instant.now(), ZONE).atStartOfDay(ZONE).toInstant();
        when(insightRepository.findAnswerStats(eq(STUDENT_ID), any(), any()))
                .thenReturn(new VocabularyAnswerStatsRow(10, 7));
        when(insightRepository.findTagAccuracy(eq(STUDENT_ID), any())).thenReturn(List.of(
                new VocabularyWeakTagRow(UUID.randomUUID(), "教育", 120, 30, 8, 4, 5, 1),
                new VocabularyWeakTagRow(UUID.randomUUID(), "环境", 200, 20, 5, 3, 6, 4),
                new VocabularyWeakTagRow(UUID.randomUUID(), "科技", 100, 0, 0, 0, 0, 0)));
        when(insightRepository.findMistakeWords(STUDENT_ID, 5))
                .thenReturn(List.of(mistakeRow(WORD_A, "benefit", 3, 0)));
        when(insightRepository.countMistakeWords(STUDENT_ID)).thenReturn(2);
        when(insightRepository.countClearedMistakeWords(STUDENT_ID)).thenReturn(1);
        when(vocabularyRepository.countReviews(STUDENT_ID)).thenReturn(18);

        VocabularyDiagnosisDataDto data = service.getDiagnosis();

        // 近 30 天窗口从今天往前 29 天的本地零点开始
        Instant expectedSince = today.minus(29, ChronoUnit.DAYS);
        verify(insightRepository).findTagAccuracy(STUDENT_ID, expectedSince);
        assertThat(data.totalLearned()).isEqualTo(18);
        assertThat(data.activeMistakes()).isEqualTo(2);
        assertThat(data.clearedMistakes()).isEqualTo(1);
        assertThat(data.attempts()).isEqualTo(10);
        assertThat(data.correctAnswers()).isEqualTo(7);
        assertThat(data.accuracyPercent()).isEqualTo(70);
        assertThat(data.weakTags()).extracting("tag").containsExactly("环境", "教育");
        assertThat(data.weakTags().get(0).wrongAnswers()).isEqualTo(4);
        assertThat(data.weakTags().get(0).accuracyPercent()).isEqualTo(33);
        assertThat(data.weakTags().get(1).accuracyPercent()).isEqualTo(80);
        assertThat(data.weakWords()).hasSize(1);
        assertThat(data.weakWords().get(0).wrongCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("weekly report splits totals, daily buckets, weak tags and previous period")
    void weeklyReportAggregatesCurrentAndPreviousPeriod() {
        LocalDate today = LocalDate.ofInstant(Instant.now(), ZONE);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate prevStart = weekStart.minusWeeks(1);
        Instant weekStartInstant = weekStart.atStartOfDay(ZONE).toInstant();
        Instant weekEndInstant = weekStart.plusWeeks(1).atStartOfDay(ZONE).toInstant();
        Instant prevStartInstant = prevStart.atStartOfDay(ZONE).toInstant();

        when(insightRepository.findNewReviewTimes(STUDENT_ID, weekStartInstant, weekEndInstant))
                .thenReturn(List.of(
                        weekStartInstant.plusSeconds(3600),
                        weekStartInstant.plusSeconds(7200)));
        when(insightRepository.findNewReviewTimes(STUDENT_ID, prevStartInstant, weekStartInstant))
                .thenReturn(List.of(prevStartInstant.plusSeconds(3600)));
        when(insightRepository.findAnswerLogs(STUDENT_ID, weekStartInstant, weekEndInstant))
                .thenReturn(List.of(
                        log(weekStartInstant.plusSeconds(4000), true),
                        log(weekStartInstant.plusSeconds(5000), false),
                        log(weekStartInstant.plusSeconds(86_400 + 100), true)));
        when(insightRepository.findAnswerStats(STUDENT_ID, prevStartInstant, weekStartInstant))
                .thenReturn(new VocabularyAnswerStatsRow(4, 3));
        Instant todayInstant = today.atStartOfDay(ZONE).toInstant().plusSeconds(60);
        when(vocabularyRepository.findLastReviewTimes(STUDENT_ID)).thenReturn(List.of(
                todayInstant,
                todayInstant.minus(1, ChronoUnit.DAYS)));
        when(vocabularyRepository.countReviews(STUDENT_ID)).thenReturn(12);
        when(vocabularyRepository.countMasteredReviews(STUDENT_ID)).thenReturn(5);
        when(insightRepository.findPeriodWeakTags(STUDENT_ID, weekStartInstant, weekEndInstant))
                .thenReturn(List.of(
                        new VocabularyPeriodTagRow("教育", 3, 2),
                        new VocabularyPeriodTagRow("环境", 2, 0),
                        new VocabularyPeriodTagRow("科技", 4, 1)));
        when(insightRepository.findTopWrongWords(STUDENT_ID, weekStartInstant, weekEndInstant, 5))
                .thenReturn(List.of(new VocabularyMistakeBriefRow(WORD_A, "benefit", "益处", 2)));

        VocabularyReportDataDto report = service.getReport(null, null);

        assertThat(report.period()).isEqualTo("week");
        assertThat(report.offset()).isZero();
        assertThat(report.startDate()).isEqualTo(weekStart.toString());
        assertThat(report.endDate()).isEqualTo(weekStart.plusDays(6).toString());
        assertThat(report.daily()).hasSize(7);
        assertThat(report.daily().get(0).date()).isEqualTo(weekStart.toString());
        assertThat(report.daily().get(0).newWords()).isEqualTo(2);
        assertThat(report.daily().get(0).answers()).isEqualTo(2);
        assertThat(report.daily().get(0).correctAnswers()).isEqualTo(1);
        assertThat(report.daily().get(1).answers()).isEqualTo(1);
        assertThat(report.totals().newWords()).isEqualTo(2);
        assertThat(report.totals().answers()).isEqualTo(3);
        assertThat(report.totals().correctAnswers()).isEqualTo(2);
        assertThat(report.totals().accuracyPercent()).isEqualTo(67);
        assertThat(report.totals().studyDays()).isEqualTo(2);
        assertThat(report.totals().learnedNow()).isEqualTo(12);
        assertThat(report.totals().masteredNow()).isEqualTo(5);
        assertThat(report.totals().streakDays()).isEqualTo(2);
        assertThat(report.previous().newWords()).isEqualTo(1);
        assertThat(report.previous().answers()).isEqualTo(4);
        assertThat(report.previous().correctAnswers()).isEqualTo(3);
        assertThat(report.previous().accuracyPercent()).isEqualTo(75);
        assertThat(report.weakTags()).extracting("tag").containsExactly("教育", "科技");
        assertThat(report.weakTags().get(0).accuracyPercent()).isEqualTo(33);
        assertThat(report.topWords()).hasSize(1);
        assertThat(report.topWords().get(0).wrongCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("monthly report offset walks back whole months and keeps every day")
    void monthlyReportWithOffset() {
        LocalDate today = LocalDate.ofInstant(Instant.now(), ZONE);
        LocalDate thisMonth = today.withDayOfMonth(1);
        LocalDate monthStart = thisMonth.minusMonths(1);
        Instant start = monthStart.atStartOfDay(ZONE).toInstant();
        Instant end = thisMonth.atStartOfDay(ZONE).toInstant();
        when(insightRepository.findNewReviewTimes(eq(STUDENT_ID), any(), any())).thenReturn(List.of());
        when(insightRepository.findAnswerLogs(eq(STUDENT_ID), any(), any())).thenReturn(List.of());
        when(insightRepository.findAnswerStats(eq(STUDENT_ID), any(), any()))
                .thenReturn(new VocabularyAnswerStatsRow(0, 0));
        when(vocabularyRepository.findLastReviewTimes(STUDENT_ID)).thenReturn(List.of());

        VocabularyReportDataDto report = service.getReport("month", 1);

        verify(insightRepository).findNewReviewTimes(STUDENT_ID, start, end);
        assertThat(report.period()).isEqualTo("month");
        assertThat(report.offset()).isEqualTo(1);
        assertThat(report.startDate()).isEqualTo(monthStart.toString());
        assertThat(report.endDate()).isEqualTo(thisMonth.minusDays(1).toString());
        assertThat(report.daily()).hasSize(monthStart.lengthOfMonth());
        assertThat(report.totals().answers()).isZero();
        assertThat(report.totals().accuracyPercent()).isNull();
        assertThat(report.previous().accuracyPercent()).isNull();
        assertThat(report.weakTags()).isEmpty();
        assertThat(report.topWords()).isEmpty();
    }

    @Test
    @DisplayName("invalid period, offset, limit and non-student callers are rejected")
    void rejectsInvalidInputAndRoles() {
        assertThatThrownBy(() -> service.getReport("year", 0))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("period"));
        assertThatThrownBy(() -> service.getReport("week", -1))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("offset"));
        assertThatThrownBy(() -> service.getReport("week", 25))
                .isInstanceOf(AuthException.class);
        assertThatThrownBy(() -> service.getMistakes("0"))
                .isInstanceOf(AuthException.class);
        verify(insightRepository, never()).findMistakeWords(any(), anyInt());

        authenticate(UserRole.ADMIN);
        assertThatThrownBy(service::getDiagnosis).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.getReport("week", 0))
                .isInstanceOf(AccessDeniedException.class);
    }

    // --- fixtures ---

    private static VocabularyMistakeRow mistakeRow(UUID wordId, String word, int wrongCount, int streak) {
        return new VocabularyMistakeRow(
                wordId,
                word,
                "/ˈbenɪfɪt/",
                "/ˈbenɪfɪt/",
                "n.",
                "益处",
                "an advantage or profit",
                "Regular exercise has many benefits.",
                "规律运动有很多益处。",
                "HEALTH",
                "B2",
                "benefit from",
                null,
                null,
                null,
                "LEARNING",
                3.0,
                Instant.parse("2026-12-20T00:00:00Z"),
                wrongCount,
                streak,
                Instant.parse("2026-12-20T00:00:00Z"),
                Instant.parse("2026-12-21T00:00:00Z"));
    }

    private static VocabularyAnswerLogRow log(Instant answeredAt, boolean correct) {
        return new VocabularyAnswerLogRow(
                UUID.randomUUID(),
                STUDENT_ID,
                WORD_A,
                "CLOZE",
                correct ? "GOOD" : "AGAIN",
                correct,
                1200,
                answeredAt);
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