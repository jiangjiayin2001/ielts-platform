package com.ielts.platform.business.vocabulary.service;

import com.ielts.platform.business.admin.domain.LikePattern;
import com.ielts.platform.business.admin.dto.PageMetaDto;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.vocabulary.domain.FsrsRating;
import com.ielts.platform.business.vocabulary.domain.FsrsResult;
import com.ielts.platform.business.vocabulary.domain.FsrsScheduler;
import com.ielts.platform.business.vocabulary.domain.FsrsState;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyDistractorRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyException;
import com.ielts.platform.business.vocabulary.domain.VocabularyReviewRow;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStateCountRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStudyMode;
import com.ielts.platform.business.vocabulary.domain.VocabularyStudyWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTopic;
import com.ielts.platform.business.vocabulary.domain.VocabularyTopicStatRow;
import com.ielts.platform.business.vocabulary.dto.VocabularyAnswerDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyAnswerRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyDistractorDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyHeatmapDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyLibraryDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyLibraryItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyReviewQueueDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularySettingsRequest;
import com.ielts.platform.business.vocabulary.dto.VocabularyStateCountsDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyStatsDataDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyStudyItemDto;
import com.ielts.platform.business.vocabulary.dto.VocabularyTopicStatDto;
import com.ielts.platform.business.vocabulary.repository.VocabularyRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
/**
 * FSRS vocabulary study slice (T57): daily queue, active-recall answer, statistics, settings and
 * library browsing.
 *
 * <p>Security invariants: the learner id always comes from the validated JWT
 * ({@link CurrentUser}), never from request input; every read and write is scoped by
 * {@code user_id}. FSRS itself is a pure function in {@link FsrsScheduler}.
 */
@Service
public class VocabularyStudyService {

    private static final int DEFAULT_QUEUE_LIMIT = 20;
    private static final int MAX_QUEUE_LIMIT = 100;
    private static final int DISTRACTOR_COUNT = 3;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MIN_NEW_PER_DAY = 5;
    private static final int MAX_NEW_PER_DAY = 200;
    private static final double MASTERY_STABILITY_DAYS = 21.0;
    private static final int HEATMAP_DAYS = 30;
    private static final double[] ALLOWED_RETENTIONS = {0.8, 0.85, 0.9, 0.95};
    private static final Set<String> VALID_CEFR = Set.of("A1", "A2", "B1", "B2", "C1", "C2");
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final VocabularyRepository repository;

    public VocabularyStudyService(VocabularyRepository repository) {
        this.repository = repository;
    }

    /** Daily study queue: due reviews first, then new words within the daily quota. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyQueueDataDto getQueue(String rawLimit) {
        UUID userId = requireStudentId();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularySettingsRow settings = settingsOf(userId);
        int limit = normalizeQueueLimit(rawLimit, settings.newPerDay());

        List<VocabularyStudyWordRow> dueRows = repository.findDueReviewWords(userId, now, limit);
        int remaining = limit - dueRows.size();
        List<VocabularyStudyWordRow> newRows = List.of();
        if (remaining > 0) {
            ZoneId zone = zoneOf(userId);
            LocalDate today = LocalDate.ofInstant(now, zone);
            Instant start = today.atStartOfDay(zone).toInstant();
            Instant end = today.plusDays(1).atStartOfDay(zone).toInstant();
            int newToday = repository.countReviewsCreatedBetween(userId, start, end);
            int availableNew = Math.max(0, settings.newPerDay() - newToday);
            int newLimit = Math.min(remaining, availableNew);
            if (newLimit > 0) {
                UUID bookId = repository.findEffectiveBookId(userId).orElse(null);
                newRows = repository.findNewStudyWords(userId, newLimit, bookId);
            }
        }

        // 一次查清这批词里哪些已经在生词本，卡片直接显示收藏状态，避免逐张请求。
        List<UUID> queueWordIds = new ArrayList<>(dueRows.size() + newRows.size());
        dueRows.forEach(row -> queueWordIds.add(row.wordId()));
        newRows.forEach(row -> queueWordIds.add(row.wordId()));
        Set<UUID> favoritedIds = repository.findFavoritedWordIds(userId, queueWordIds);
        Map<UUID, List<String>> tagNames = repository.findTagNamesByWordIds(queueWordIds);

        List<VocabularyStudyItemDto> items = new ArrayList<>(dueRows.size() + newRows.size());
        for (VocabularyStudyWordRow row : dueRows) {
            items.add(toStudyItem(
                    row,
                    false,
                    favoritedIds.contains(row.wordId()),
                    tagNames.getOrDefault(row.wordId(), List.of())));
        }
        for (VocabularyStudyWordRow row : newRows) {
            items.add(toStudyItem(
                    row,
                    true,
                    favoritedIds.contains(row.wordId()),
                    tagNames.getOrDefault(row.wordId(), List.of())));
        }
        return new VocabularyQueueDataDto(
                repository.countDueReviews(userId, now),
                newRows.size(),
                settings.newPerDay(),
                items);
    }

    /**
     * 每日复习队列：只从「学过的词」里抽，今天到期的排最前，其余按当天日期做种子打散，
     * 同一天多次打开拿到的是同一批词（百词斩式的「今日复习任务」）。
     */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyReviewQueueDataDto getReviewQueue(String rawLimit) {
        UUID userId = requireStudentId();
        int limit = normalizeQueueLimit(rawLimit);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        long seed = LocalDate.ofInstant(now, zoneOf(userId)).toEpochDay();

        List<VocabularyStudyWordRow> rows = repository.findReviewWords(userId, now, seed, limit);
        List<UUID> wordIds = new ArrayList<>(rows.size());
        rows.forEach(row -> wordIds.add(row.wordId()));
        Set<UUID> favoritedIds = wordIds.isEmpty()
                ? Set.of()
                : repository.findFavoritedWordIds(userId, wordIds);
        Map<UUID, List<String>> tagNames = repository.findTagNamesByWordIds(wordIds);

        List<VocabularyStudyItemDto> items = new ArrayList<>(rows.size());
        for (VocabularyStudyWordRow row : rows) {
            items.add(toStudyItem(
                    row,
                    false,
                    favoritedIds.contains(row.wordId()),
                    tagNames.getOrDefault(row.wordId(), List.of())));
        }
        return new VocabularyReviewQueueDataDto(
                repository.countReviews(userId),
                repository.countDueReviews(userId, now),
                items);
    }

    /** Records one recall answer, runs FSRS and stores the next due instant. */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularyAnswerDataDto answer(VocabularyAnswerRequest request) {
        UUID userId = requireStudentId();
        if (request == null) {
            throw VocabularyException.ratingInvalid();
        }
        UUID wordId = requireUuid(request.wordId(), "wordId");
        FsrsRating rating = parseRating(request.rating());
        VocabularyStudyMode mode = parseMode(request.mode());
        repository.findWord(wordId).orElseThrow(VocabularyException::studyWordNotFound);

        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularySettingsRow settings = settingsOf(userId);
        VocabularyReviewRow existing = repository.findReview(userId, wordId).orElse(null);
        FsrsState current = existing == null
                ? FsrsState.initial()
                : new FsrsState(
                        existing.state(),
                        existing.stability(),
                        existing.difficulty(),
                        existing.reps(),
                        existing.lapses());
        double elapsedDays = 0.0;
        if (existing != null && existing.lastReviewAt() != null) {
            long elapsedMillis = Duration.between(existing.lastReviewAt(), now).toMillis();
            if (elapsedMillis > 0) {
                elapsedDays = elapsedMillis / (double) MILLIS_PER_DAY;
            }
        }
        FsrsResult result = FsrsScheduler.schedule(
                current, rating, elapsedDays, settings.targetRetention());
        double intervalDays = result.intervalDays();
        Instant dueAt = now.plusMillis(Math.round(intervalDays * MILLIS_PER_DAY));
        // 「答错次数」独立于 FSRS 的 lapses：新词第一次答错在 FSRS 里不算遗忘（lapses 仍为 0），
        // 但对学员来说就是错了一次，所以每次评 AGAIN 都记一次，供复习队列加权。
        int wrongCount = (existing == null ? 0 : existing.wrongCount())
                + (rating == FsrsRating.AGAIN ? 1 : 0);
        // 错词本「连续答对 2 次移出」：答错清零，答对加一（新词第一次答对从 1 起算）。
        int correctStreak = rating == FsrsRating.AGAIN
                ? 0
                : (existing == null ? 1 : existing.correctStreak() + 1);
        Instant lastWrongAt = rating == FsrsRating.AGAIN
                ? now
                : (existing == null ? null : existing.lastWrongAt());
        VocabularyReviewRow row = new VocabularyReviewRow(
                existing == null ? UUID.randomUUID() : existing.id(),
                userId,
                wordId,
                result.next().state(),
                result.next().stability(),
                result.next().difficulty(),
                result.next().reps(),
                result.next().lapses(),
                wrongCount,
                correctStreak,
                lastWrongAt,
                now,
                dueAt,
                existing == null ? now : existing.createdAt(),
                now);
        repository.upsertReview(row);
        // 每次作答都记流水（含答错后的重练卡），周报 / 月报按天聚合用。
        repository.insertAnswerLog(new VocabularyAnswerLogRow(
                UUID.randomUUID(),
                userId,
                wordId,
                mode.name(),
                rating.name(),
                rating != FsrsRating.AGAIN,
                normalizeElapsedMs(request.elapsedMs()),
                now));
        return new VocabularyAnswerDataDto(
                row.state(),
                row.stability(),
                row.difficulty(),
                (int) intervalDays,
                formatUtc(dueAt));
    }

    /** Overall FSRS statistics, topic mastery and the last-30-days heatmap. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyStatsDataDto getStats() {
        UUID userId = requireStudentId();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        ZoneId zone = zoneOf(userId);
        LocalDate today = LocalDate.ofInstant(now, zone);
        Instant startOfDay = today.atStartOfDay(zone).toInstant();
        Instant endOfDay = today.plusDays(1).atStartOfDay(zone).toInstant();
        VocabularySettingsRow settings = settingsOf(userId);

        // 「词库总词数」必须跟着当前词书走，否则学员选了 60 词的词书，统计里却显示全库 1.4 万词，
        // 未学数量会虚高到离谱。已学超出当前词书（换过词书）时按 0 兜底。
        UUID bookId = repository.findEffectiveBookId(userId).orElse(null);
        int totalWords = (int) repository.countLibraryWords(null, null, null, bookId);
        int learned = repository.countReviews(userId);
        int mastered = repository.countMasteredReviews(userId);
        int dueToday = repository.countDueReviews(userId, now);
        int newToday = repository.countReviewsCreatedBetween(userId, startOfDay, endOfDay);

        Map<String, Integer> stateCounts = new HashMap<>();
        for (VocabularyStateCountRow row : repository.countReviewsByState(userId)) {
            if (row.state() != null) {
                stateCounts.put(row.state().toUpperCase(Locale.ROOT), row.count());
            }
        }
        int storedNew = stateCounts.getOrDefault(FsrsState.NEW, 0);
        int learning = stateCounts.getOrDefault(FsrsState.LEARNING, 0);
        int review = stateCounts.getOrDefault(FsrsState.REVIEW, 0);
        int relearning = stateCounts.getOrDefault(FsrsState.RELEARNING, 0);
        int notStarted = Math.max(0, totalWords - learned) + storedNew;
        VocabularyStateCountsDto byState = new VocabularyStateCountsDto(
                notStarted, learning, review, relearning);

        // 话题掌握度改成按管理员可维护的标签聚合，顺序由标签的排序字段决定。
        List<VocabularyTopicStatDto> byTopic = new ArrayList<>();
        for (VocabularyTopicStatRow row : repository.countTopicStats(userId)) {
            byTopic.add(new VocabularyTopicStatDto(
                    row.topic(),
                    row.topic(),
                    row.total(),
                    row.mastered()));
        }

        List<Instant> reviewTimes = repository.findLastReviewTimes(userId);
        Set<LocalDate> activeDates = new HashSet<>();
        Map<LocalDate, Integer> heatmapCounts = new HashMap<>();
        LocalDate heatmapStart = today.minusDays(HEATMAP_DAYS - 1L);
        for (Instant reviewedAt : reviewTimes) {
            if (reviewedAt == null) {
                continue;
            }
            LocalDate date = LocalDate.ofInstant(reviewedAt, zone);
            activeDates.add(date);
            if (!date.isBefore(heatmapStart) && !date.isAfter(today)) {
                heatmapCounts.merge(date, 1, Integer::sum);
            }
        }
        List<VocabularyHeatmapDto> heatmap = new ArrayList<>(HEATMAP_DAYS);
        for (int i = 0; i < HEATMAP_DAYS; i++) {
            LocalDate date = heatmapStart.plusDays(i);
            heatmap.add(new VocabularyHeatmapDto(
                    ISO_DATE.format(date),
                    heatmapCounts.getOrDefault(date, 0)));
        }
        int streakDays = computeStreak(activeDates, today);

        return new VocabularyStatsDataDto(
                totalWords,
                learned,
                mastered,
                dueToday,
                newToday,
                streakDays,
                settings.targetRetention(),
                settings.newPerDay(),
                byState,
                byTopic,
                heatmap);
    }

    @PreAuthorize("hasRole('STUDENT')")
    public VocabularySettingsDto getSettings() {
        UUID userId = requireStudentId();
        VocabularySettingsRow settings = settingsOf(userId);
        return new VocabularySettingsDto(settings.newPerDay(), settings.targetRetention());
    }

    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularySettingsDto updateSettings(VocabularySettingsRequest request) {
        UUID userId = requireStudentId();
        if (request == null || request.newPerDay() == null) {
            throw AuthException.validation("newPerDay", "Must be between 5 and 200.");
        }
        int newPerDay = request.newPerDay();
        if (newPerDay < MIN_NEW_PER_DAY || newPerDay > MAX_NEW_PER_DAY) {
            throw AuthException.validation("newPerDay", "Must be between 5 and 200.");
        }
        Double requestedRetention = request.targetRetention();
        if (requestedRetention == null || !isAllowedRetention(requestedRetention)) {
            throw AuthException.validation(
                    "targetRetention", "Must be one of 0.8, 0.85, 0.9 or 0.95.");
        }
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularySettingsRow existing = repository.findSettings(userId).orElse(null);
        UUID bookId = existing != null
                ? existing.bookId()
                : repository.findEffectiveBookId(userId).orElse(null);
        if (bookId == null) {
            throw VocabularyException.bookNotFound();
        }
        VocabularySettingsRow row = new VocabularySettingsRow(
                userId,
                bookId,
                newPerDay,
                requestedRetention,
                true,
                existing == null ? now : existing.createdAt(),
                now);
        repository.upsertSettings(row);
        return new VocabularySettingsDto(row.newPerDay(), row.targetRetention());
    }

    /** Paginated word-bank browser of the selected book with the learner's mastery state. */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyLibraryDataDto getLibrary(
            String rawTag,
            String rawCefr,
            String rawKeyword,
            Integer rawPage,
            Integer rawSize
    ) {
        UUID userId = requireStudentId();
        String tag = normalizeTag(rawTag);
        String cefr = normalizeCefr(rawCefr);
        String keyword = trimToNull(rawKeyword);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            throw AuthException.validation("keyword", "Must be at most 100 characters.");
        }
        String pattern = keyword == null ? null : LikePattern.containsPattern(keyword);
        int page = normalizePage(rawPage);
        int size = normalizePageSize(rawSize);
        UUID bookId = repository.findEffectiveBookId(userId).orElse(null);

        long totalElements = repository.countLibraryWords(pattern, tag, cefr, bookId);
        long offset = (long) page * size;
        List<VocabularyStudyWordRow> rows = totalElements == 0 || offset >= totalElements
                ? List.of()
                : repository.findLibraryWords(pattern, tag, cefr, userId, bookId, size, offset);
        List<UUID> wordIds = rows.stream().map(VocabularyStudyWordRow::wordId).toList();
        Map<UUID, List<String>> tagNames = repository.findTagNamesByWordIds(wordIds);
        List<VocabularyLibraryItemDto> items = rows.stream()
                .map(row -> toLibraryItem(
                        row, tagNames.getOrDefault(row.wordId(), List.of())))
                .toList();
        int totalPages = totalElements == 0
                ? 0
                : (int) ((totalElements + size - 1) / size);
        return new VocabularyLibraryDataDto(
                items,
                new PageMetaDto(page, size, totalElements, totalPages));
    }

    private VocabularyStudyItemDto toStudyItem(
            VocabularyStudyWordRow row,
            boolean isNew,
            boolean favorited,
            List<String> tags
    ) {
        List<VocabularyDistractorRow> distractorRows = repository.findDistractors(
                row.wordId(), row.topic(), List.of(row.wordId()), DISTRACTOR_COUNT);
        List<VocabularyDistractorDto> distractors = distractorRows.stream()
                .map(d -> new VocabularyDistractorDto(
                        d.wordId().toString(), d.word(), d.meaningCn()))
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
                isNew || row.state() == null || FsrsState.NEW.equals(row.state()),
                formatUtc(row.dueAt()),
                distractors,
                favorited,
                tags);
    }

    private static VocabularyLibraryItemDto toLibraryItem(
            VocabularyStudyWordRow row, List<String> tags) {
        String state = row.state() == null ? FsrsState.NEW : row.state();
        double stability = row.stability() == null ? 0.0 : row.stability();
        boolean mastered = FsrsState.REVIEW.equals(state)
                && stability >= MASTERY_STABILITY_DAYS;
        return new VocabularyLibraryItemDto(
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
                state,
                stability,
                mastered,
                tags);
    }

    private VocabularySettingsRow settingsOf(UUID userId) {
        return repository.findSettings(userId).orElseGet(() -> new VocabularySettingsRow(
                userId,
                null,
                VocabularySettingsRow.DEFAULT_NEW_PER_DAY,
                VocabularySettingsRow.DEFAULT_TARGET_RETENTION,
                false,
                null,
                null));
    }

    private ZoneId zoneOf(UUID userId) {
        String raw = repository.findUserTimezone(userId);
        if (raw == null || raw.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(raw.strip());
        } catch (RuntimeException ex) {
            return ZoneOffset.UTC;
        }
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

    private static FsrsRating parseRating(String raw) {
        if (raw != null && !raw.isBlank()) {
            try {
                return FsrsRating.valueOf(raw.strip().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw VocabularyException.ratingInvalid();
            }
        }
        throw VocabularyException.ratingInvalid();
    }

    private static VocabularyStudyMode parseMode(String raw) {
        VocabularyStudyMode mode = VocabularyStudyMode.fromCode(raw);
        if (mode == null) {
            throw VocabularyException.studyModeInvalid();
        }
        return mode;
    }

    private static Integer normalizeElapsedMs(Integer raw) {
        if (raw == null || raw < 0) {
            return null;
        }
        return Math.min(raw, 86_400_000);
    }

    private static boolean isAllowedRetention(double value) {
        for (double allowed : ALLOWED_RETENTIONS) {
            if (Math.abs(allowed - value) < 1e-9) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeTag(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        if (value.length() > 40) {
            throw AuthException.validation("tag", "Must be at most 40 characters.");
        }
        return value;
    }

    private static String normalizeCefr(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return null;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        if (!VALID_CEFR.contains(upper)) {
            throw AuthException.validation("cefr", "Must be one of A1, A2, B1, B2, C1 or C2.");
        }
        return upper;
    }

    private static int normalizeQueueLimit(String rawLimit) {
        return normalizeQueueLimit(rawLimit, DEFAULT_QUEUE_LIMIT);
    }

    /**
     * 未显式传 {@code limit} 时，队列容量跟随学员的「每日新词」目标，否则把每日目标设成 50/100/200
     * 的学员会被默认的 20 条卡住，永远学不完当天的量。
     */
    private static int normalizeQueueLimit(String rawLimit, int fallbackLimit) {
        if (rawLimit == null || rawLimit.isBlank()) {
            return Math.min(MAX_QUEUE_LIMIT, Math.max(DEFAULT_QUEUE_LIMIT, fallbackLimit));
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawLimit.strip());
        } catch (NumberFormatException ex) {
            throw AuthException.validation("limit", "Must be an integer between 1 and 100.");
        }
        if (parsed < 1) {
            throw AuthException.validation("limit", "Must be at least 1.");
        }
        return Math.min(parsed, MAX_QUEUE_LIMIT);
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

    private static int normalizePageSize(Integer rawSize) {
        if (rawSize == null) {
            return DEFAULT_PAGE_SIZE;
        }
        if (rawSize < 1) {
            throw AuthException.validation("size", "Must be at least 1.");
        }
        return Math.min(rawSize, MAX_PAGE_SIZE);
    }

    private static String trimToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static UUID requireUuid(String raw, String field) {
        if (raw == null || raw.isBlank() || raw.length() > 36) {
            throw AuthException.validation(field, "Must be a valid UUID.");
        }
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException ex) {
            throw AuthException.validation(field, "Must be a valid UUID.");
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
