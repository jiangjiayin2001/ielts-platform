package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.FsrsState;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerStatsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyDistractorRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeBriefRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMastery;
import com.ielts.platform.business.vocabulary.domain.VocabularyPeriodTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTopic;
import com.ielts.platform.business.vocabulary.domain.VocabularyWeakTagRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyDiagnosisDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyDistractorDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeBriefDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeListDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyMistakeQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportDailyDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportPreviousDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportTopWordDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportTotalsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReportWeakTagDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyStudyItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyWeakTagDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyInsightRepository;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Vocabulary insight slice: mistake book + weak-word diagnosis (P2) and weekly / monthly
 * learning reports (P3).
 *
 * <p>Security invariants: the learner id always comes from the validated JWT
 * ({@link CurrentUser}); every read is scoped by {@code user_id}.
 */
@Service
public class VocabularyInsightService {

    private static final int DEFAULT_MISTAKE_LIMIT = 200;
    private static final int MAX_MISTAKE_LIMIT = 500;
    private static final int DEFAULT_QUEUE_LIMIT = 20;
    private static final int MAX_QUEUE_LIMIT = 100;
    private static final int DISTRACTOR_COUNT = 3;
    private static final int DIAGNOSIS_WINDOW_DAYS = 30;
    private static final int TOP_WORDS_LIMIT = 5;
    private static final int REPORT_WEAK_TAGS_LIMIT = 3;
    private static final int MAX_REPORT_OFFSET = 24;
    private static final double MASTERY_STABILITY_DAYS = VocabularyMastery.STABILITY_DAYS;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final VocabularyInsightRepository insightRepository;
    private final VocabularyRepository vocabularyRepository;

    public VocabularyInsightService(
            VocabularyInsightRepository insightRepository,
            VocabularyRepository vocabularyRepository
    ) {
        this.insightRepository = insightRepository;
        this.vocabularyRepository = vocabularyRepository;
    }

    /** 错词本列表：答错过的词，错得越多越靠前；连续答对 2 次的词已自动移出。 */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyMistakeListDataDto getMistakes(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeLimit(rawLimit, DEFAULT_MISTAKE_LIMIT, MAX_MISTAKE_LIMIT);
        List<VocabularyMistakeRow> rows = insightRepository.findMistakeWords(userId, limit);
        List<UUID> wordIds = rows.stream().map(VocabularyMistakeRow::wordId).toList();
        Set<UUID> favoritedIds = wordIds.isEmpty()
                ? Set.of()
                : vocabularyRepository.findFavoritedWordIds(userId, wordIds);
        Map<UUID, List<String>> tagNames = vocabularyRepository.findTagNamesByWordIds(wordIds);

        List<VocabularyMistakeItemDto> items = new ArrayList<>(rows.size());
        for (VocabularyMistakeRow row : rows) {
            items.add(toMistakeItem(
                    row,
                    favoritedIds.contains(row.wordId()),
                    tagNames.getOrDefault(row.wordId(), List.of())));
        }
        return new VocabularyMistakeListDataDto(
                items,
                insightRepository.countMistakeWords(userId),
                insightRepository.countClearedMistakeWords(userId));
    }

    /** 错词重练队列：把当前错词本里的词按「错得最多 → 最近答错」的顺序排成学习卡。 */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyMistakeQueueDataDto getMistakeQueue(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeLimit(rawLimit, DEFAULT_QUEUE_LIMIT, MAX_QUEUE_LIMIT);
        List<VocabularyMistakeRow> rows = insightRepository.findMistakeWords(userId, limit);
        List<UUID> wordIds = rows.stream().map(VocabularyMistakeRow::wordId).toList();
        Set<UUID> favoritedIds = wordIds.isEmpty()
                ? Set.of()
                : vocabularyRepository.findFavoritedWordIds(userId, wordIds);
        Map<UUID, List<String>> tagNames = vocabularyRepository.findTagNamesByWordIds(wordIds);

        List<VocabularyStudyItemDto> items = new ArrayList<>(rows.size());
        for (VocabularyMistakeRow row : rows) {
            items.add(toStudyItem(
                    row,
                    favoritedIds.contains(row.wordId()),
                    tagNames.getOrDefault(row.wordId(), List.of())));
        }
        return new VocabularyMistakeQueueDataDto(
                insightRepository.countMistakeWords(userId),
                insightRepository.countClearedMistakeWords(userId),
                items);
    }

    /** 薄弱词诊断：整体近 30 天正确率 + 按标签（话题）聚合的错词与答错情况。 */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyDiagnosisDataDto getDiagnosis() {
        UUID userId = requireStudentId();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        ZoneId zone = zoneOf(userId);
        LocalDate today = LocalDate.ofInstant(now, zone);
        Instant since = today.minusDays(DIAGNOSIS_WINDOW_DAYS - 1L).atStartOfDay(zone).toInstant();

        VocabularyAnswerStatsRow stats = insightRepository.findAnswerStats(userId, since, now.plusSeconds(1));
        List<VocabularyWeakTagDto> weakTags = new ArrayList<>();
        for (VocabularyWeakTagRow row : insightRepository.findTagAccuracy(userId, since)) {
            if (row.wrongWords() <= 0 && row.wrongAnswers() <= 0) {
                continue;
            }
            weakTags.add(new VocabularyWeakTagDto(
                    row.tag(),
                    row.totalWords(),
                    row.learned(),
                    row.mastered(),
                    row.wrongWords(),
                    row.attempts(),
                    row.wrongAnswers(),
                    percent(row.attempts() - row.wrongAnswers(), row.attempts())));
        }
        weakTags.sort(Comparator
                .comparingInt(VocabularyWeakTagDto::wrongAnswers).reversed()
                .thenComparing(Comparator.comparingInt(VocabularyWeakTagDto::wrongWords).reversed())
                .thenComparing(VocabularyWeakTagDto::tag));

        List<VocabularyMistakeBriefDto> weakWords = insightRepository
                .findMistakeWords(userId, TOP_WORDS_LIMIT)
                .stream()
                .map(row -> new VocabularyMistakeBriefDto(
                        row.wordId().toString(),
                        row.word(),
                        row.meaningCn(),
                        row.wrongCount()))
                .toList();
        return new VocabularyDiagnosisDataDto(
                vocabularyRepository.countReviews(userId),
                insightRepository.countMistakeWords(userId),
                insightRepository.countClearedMistakeWords(userId),
                stats.attempts(),
                stats.correctAnswers(),
                percent(stats.correctAnswers(), stats.attempts()),
                weakTags,
                weakWords);
    }

    /** 学习周报 / 月报：自然周（周一到周日）或自然月，可往前翻 offset 期并和上一期对比。 */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyReportDataDto getReport(String rawPeriod, Integer rawOffset) {
        UUID userId = requireStudentId();
        String period = normalizePeriod(rawPeriod);
        int offset = normalizeOffset(rawOffset);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        ZoneId zone = zoneOf(userId);
        LocalDate today = LocalDate.ofInstant(now, zone);

        LocalDate start;
        LocalDate endExclusive;
        LocalDate previousStart;
        LocalDate previousEndExclusive;
        if ("month".equals(period)) {
            LocalDate currentMonthStart = today.withDayOfMonth(1);
            start = currentMonthStart.minusMonths(offset);
            endExclusive = start.plusMonths(1);
            previousStart = start.minusMonths(1);
            previousEndExclusive = start;
        } else {
            LocalDate currentWeekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            start = currentWeekStart.minusWeeks(offset);
            endExclusive = start.plusWeeks(1);
            previousStart = start.minusWeeks(1);
            previousEndExclusive = start;
        }
        Instant startInstant = start.atStartOfDay(zone).toInstant();
        Instant endInstant = endExclusive.atStartOfDay(zone).toInstant();
        Instant previousStartInstant = previousStart.atStartOfDay(zone).toInstant();
        Instant previousEndInstant = previousEndExclusive.atStartOfDay(zone).toInstant();

        List<Instant> newReviewTimes = insightRepository.findNewReviewTimes(userId, startInstant, endInstant);
        List<VocabularyAnswerLogRow> logs = insightRepository.findAnswerLogs(userId, startInstant, endInstant);
        VocabularyAnswerStatsRow previousStats =
                insightRepository.findAnswerStats(userId, previousStartInstant, previousEndInstant);
        int previousNewWords = insightRepository
                .findNewReviewTimes(userId, previousStartInstant, previousEndInstant)
                .size();

        Map<LocalDate, int[]> buckets = new LinkedHashMap<>();
        for (LocalDate cursor = start; cursor.isBefore(endExclusive); cursor = cursor.plusDays(1)) {
            // [newWords, answers, correctAnswers]
            buckets.put(cursor, new int[3]);
        }
        for (Instant createdAt : newReviewTimes) {
            if (createdAt == null) {
                continue;
            }
            int[] bucket = buckets.get(LocalDate.ofInstant(createdAt, zone));
            if (bucket != null) {
                bucket[0]++;
            }
        }
        int answers = 0;
        int correctAnswers = 0;
        for (VocabularyAnswerLogRow log : logs) {
            if (log.answeredAt() == null) {
                continue;
            }
            answers++;
            if (log.correct()) {
                correctAnswers++;
            }
            int[] bucket = buckets.get(LocalDate.ofInstant(log.answeredAt(), zone));
            if (bucket != null) {
                bucket[1]++;
                if (log.correct()) {
                    bucket[2]++;
                }
            }
        }
        List<VocabularyReportDailyDto> daily = new ArrayList<>(buckets.size());
        int studyDays = 0;
        for (Map.Entry<LocalDate, int[]> entry : buckets.entrySet()) {
            int[] bucket = entry.getValue();
            if (bucket[0] > 0 || bucket[1] > 0) {
                studyDays++;
            }
            daily.add(new VocabularyReportDailyDto(
                    ISO_DATE.format(entry.getKey()),
                    bucket[0],
                    bucket[1],
                    bucket[2]));
        }

        int streakDays = computeStreak(activeDates(userId, zone), today);
        VocabularyReportTotalsDto totals = new VocabularyReportTotalsDto(
                newReviewTimes.size(),
                answers,
                correctAnswers,
                percent(correctAnswers, answers),
                studyDays,
                vocabularyRepository.countReviews(userId),
                vocabularyRepository.countMasteredReviews(userId),
                streakDays);
        VocabularyReportPreviousDto previous = new VocabularyReportPreviousDto(
                previousNewWords,
                previousStats.attempts(),
                previousStats.correctAnswers(),
                percent(previousStats.correctAnswers(), previousStats.attempts()));

        List<VocabularyReportWeakTagDto> weakTags = new ArrayList<>();
        for (VocabularyPeriodTagRow row : insightRepository.findPeriodWeakTags(userId, startInstant, endInstant)) {
            if (row.wrongAnswers() <= 0 || weakTags.size() >= REPORT_WEAK_TAGS_LIMIT) {
                continue;
            }
            weakTags.add(new VocabularyReportWeakTagDto(
                    row.tag(),
                    row.attempts(),
                    row.wrongAnswers(),
                    percent(row.attempts() - row.wrongAnswers(), row.attempts())));
        }
        List<VocabularyReportTopWordDto> topWords = new ArrayList<>();
        for (VocabularyMistakeBriefRow row
                : insightRepository.findTopWrongWords(userId, startInstant, endInstant, TOP_WORDS_LIMIT)) {
            topWords.add(new VocabularyReportTopWordDto(
                    row.wordId().toString(),
                    row.word(),
                    row.meaningZh(),
                    row.wrongCount()));
        }
        return new VocabularyReportDataDto(
                period,
                offset,
                ISO_DATE.format(start),
                ISO_DATE.format(endExclusive.minusDays(1)),
                totals,
                previous,
                daily,
                weakTags,
                topWords);
    }

    private Set<LocalDate> activeDates(UUID userId, ZoneId zone) {
        Set<LocalDate> activeDates = new HashSet<>();
        for (Instant reviewedAt : vocabularyRepository.findLastReviewTimes(userId)) {
            if (reviewedAt != null) {
                activeDates.add(LocalDate.ofInstant(reviewedAt, zone));
            }
        }
        return activeDates;
    }

    private VocabularyMistakeItemDto toMistakeItem(
            VocabularyMistakeRow row,
            boolean favorited,
            List<String> tags
    ) {
        String phonetic = row.phoneticUs() != null && !row.phoneticUs().isBlank()
                ? row.phoneticUs()
                : row.phoneticUk();
        boolean mastered = FsrsState.REVIEW.equals(row.state())
                && row.stability() != null
                && row.stability() >= MASTERY_STABILITY_DAYS;
        return new VocabularyMistakeItemDto(
                row.wordId().toString(),
                row.word(),
                phonetic,
                row.meaningCn(),
                row.meaningEn(),
                row.collocation(),
                row.exampleSentence(),
                row.exampleTranslation(),
                row.cefr(),
                row.audioUkUrl(),
                row.audioUsUrl(),
                row.illustrationUrl(),
                row.wrongCount(),
                row.correctStreak(),
                formatUtc(row.lastWrongAt()),
                formatUtc(row.lastReviewAt()),
                mastered,
                favorited,
                tags);
    }

    private VocabularyStudyItemDto toStudyItem(
            VocabularyMistakeRow row,
            boolean favorited,
            List<String> tags
    ) {
        List<VocabularyDistractorRow> distractorRows = vocabularyRepository.findDistractors(
                row.wordId(), row.topic(), List.of(row.wordId()), DISTRACTOR_COUNT);
        List<VocabularyDistractorDto> distractors = distractorRows.stream()
                .map(d -> new VocabularyDistractorDto(d.wordId().toString(), d.word(), d.meaningCn()))
                .toList();
        return new VocabularyStudyItemDto(
                row.wordId().toString(),
                row.word(),
                row.phoneticUk(),
                row.phoneticUs(),
                row.partOfSpeech(),
                row.meaningCn(),
                row.meaningEn(),
                row.exampleSentence(),
                row.exampleTranslation(),
                row.topic(),
                tags.isEmpty() ? VocabularyTopic.UNCLASSIFIED_LABEL : tags.get(0),
                row.cefr(),
                row.collocation(),
                row.illustrationUrl(),
                row.audioUkUrl(),
                row.audioUsUrl(),
                false,
                formatUtc(row.dueAt()),
                distractors,
                favorited,
                tags);
    }

    private static String normalizePeriod(String rawPeriod) {
        if (rawPeriod == null || rawPeriod.isBlank()) {
            return "week";
        }
        String value = rawPeriod.strip().toLowerCase(Locale.ROOT);
        if (!"week".equals(value) && !"month".equals(value)) {
            throw AuthException.validation("period", "Must be week or month.");
        }
        return value;
    }

    private static int normalizeOffset(Integer rawOffset) {
        if (rawOffset == null) {
            return 0;
        }
        if (rawOffset < 0 || rawOffset > MAX_REPORT_OFFSET) {
            throw AuthException.validation("offset", "Must be between 0 and 24.");
        }
        return rawOffset;
    }

    private static int normalizeLimit(String rawLimit, int fallback, int max) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return fallback;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawLimit.strip());
        } catch (NumberFormatException ex) {
            throw AuthException.validation("limit", "Must be an integer between 1 and " + max + ".");
        }
        if (parsed < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(parsed, max);
    }

    private static Integer percent(int part, int total) {
        if (total <= 0) {
            return null;
        }
        return (int) Math.round(part * 100.0 / total);
    }

    private static int computeStreak(Set<LocalDate> activeDates, LocalDate today) {
        if (activeDates.isEmpty()) {
            return 0;
        }
        LocalDate cursor;
        if (activeDates.contains(today)) {
            cursor = today;
        } else if (activeDates.contains(today.minusDays(1))) {
            cursor = today.minusDays(1);
        } else {
            return 0;
        }
        int streak = 0;
        while (activeDates.contains(cursor)) {
            streak++;
            cursor = cursor.minusDays(1);
        }
        return streak;
    }

    private ZoneId zoneOf(UUID userId) {
        String raw = vocabularyRepository.findUserTimezone(userId);
        if (raw == null || raw.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(raw.strip());
        } catch (RuntimeException ex) {
            return ZoneOffset.UTC;
        }
    }

    private UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }

    private static String formatUtc(Instant instant) {
        return instant == null ? null : UTC_SECONDS.format(instant);
    }
}