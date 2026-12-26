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
import com.ielts.platform.business.vocabulary.domain.VocabularyMastery;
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
    private static final double MASTERY_STABILITY_DAYS = VocabularyMastery.STABILITY_DAYS;
    private static final int HEATMAP_DAYS = 30;
    private static final Set<String> VALID_CEFR = Set.of("A1", "A2", "B1", "B2", "C1", "C2");
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private final VocabularyRepository repository;

    public VocabularyStudyService(VocabularyRepository repository) {
        this.repository = repository;
    }

    /**
     * 当日学习队列。
     *
     * <p>规则（对齐 Anki 的两道独立配额）：
     * <ol>
     *   <li>没有有效词书（未选择 / 全被删掉）直接抛 {@code VOCABULARY_BOOK_REQUIRED}，
     *       由前端跳词书选择页，绝不擅自拿一本书出题；</li>
     *   <li>到期复习只从「已选词书」范围内取，上限是 {@code reviewPerDay} 减今天已复习数；</li>
     *   <li>新词只从「已选词书」范围内取，上限是 {@code newPerDay} 减今天已学新词数；</li>
     *   <li>{@code mode} 可指定只学新词（NEW）或只做复习（REVIEW），用于「今天没新词了，只复习」。</li>
     * </ol>
     */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyQueueDataDto getQueue(String rawLimit, String rawMode) {
        UUID userId = requireStudentId();
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        VocabularySettingsRow settings = settingsOf(userId);
        List<UUID> bookIds = requireStudyableBooks(userId);
        int limit = normalizeQueueLimit(rawLimit, settings.newPerDay() + settings.reviewPerDay());
        String mode = normalizeQueueMode(rawMode);

        ZoneId zone = zoneOf(userId);
        LocalDate today = LocalDate.ofInstant(now, zone);
        Instant start = today.atStartOfDay(zone).toInstant();
        Instant end = today.plusDays(1).atStartOfDay(zone).toInstant();

        int newDone = 0;
        int reviewDone = 0;
        for (UUID bookId : bookIds) {
            newDone += repository.countBookDayProgress(userId, bookId, "NEW", start, end);
            reviewDone += repository.countBookDayProgress(userId, bookId, "REVIEW", start, end);
        }
        int newRemaining = Math.max(0, settings.newPerDay() - newDone);
        int reviewRemaining = Math.max(0, settings.reviewPerDay() - reviewDone);

        List<VocabularyStudyWordRow> dueRows = List.of();
        if (!"NEW".equals(mode) && reviewRemaining > 0 && limit > 0) {
            dueRows = repository.findDueReviewWordsInBooks(
                    userId, bookIds, now, Math.min(limit, reviewRemaining), false);
        }
        List<VocabularyStudyWordRow> newRows = List.of();
        int newBudget = Math.min(newRemaining, limit - dueRows.size());
        if (!"REVIEW".equals(mode) && newBudget > 0) {
            newRows = repository.findNewStudyWordsInBooks(
                    userId, bookIds, newBudget, settings.studyScope());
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
        // 任务来源必须说实话：显式指定 mode 时按 mode 回，MIXED 时按这批里实际有什么回。
        String source;
        if ("REVIEW".equals(mode)) {
            source = "REVIEW";
        } else if ("NEW".equals(mode)) {
            source = "NEW";
        } else {
            source = dueRows.isEmpty() ? "NEW" : (newRows.isEmpty() ? "REVIEW" : "MIXED");
        }
        return new VocabularyQueueDataDto(
                source,
                dueRows.size(),
                newRows.size(),
                settings.newPerDay(),
                settings.reviewPerDay(),
                newDone,
                reviewDone,
                items);
    }

    /**
     * 每日复习队列：只从「学过的词」里抽，今天到期的排最前，其余按当天日期做种子打散，
     * 同一天多次打开拿到的是同一批词（百词斩式的「今日复习任务」）。
     */
    @PreAuthorize("hasRole('STUDENT')")
    public VocabularyReviewQueueDataDto getReviewQueue(String rawLimit) {
        UUID userId = requireStudentId();
        List<UUID> bookIds = requireStudyableBooks(userId);
        int limit = normalizeQueueLimit(rawLimit);
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        long seed = LocalDate.ofInstant(now, zoneOf(userId)).toEpochDay();

        List<VocabularyStudyWordRow> rows =
                repository.findReviewWords(userId, bookIds, now, seed, limit);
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

        // 统计口径跟着「已选词书」走：没选书时总量为 0、进度为 0，而不是把全库词数当成自己的。
        List<UUID> bookIds = repository.findSelectedBookIds(userId);
        UUID bookId = repository.findEffectiveBookId(userId).orElse(null);
        int totalWords = bookIds.isEmpty() ? 0 : repository.countWordsInBooks(bookIds);
        int learned = repository.countLearnedInBooks(userId, bookIds);
        int mastered = repository.countMasteredInBooks(userId, bookIds);
        int dueToday = repository.countDueReviewsInBooks(userId, bookIds, now);
        int newToday = repository.countLearnedBetween(userId, bookIds, startOfDay, endOfDay);

        Map<String, Integer> stateCounts = new HashMap<>();
        for (VocabularyStateCountRow row : repository.countReviewsByState(userId, bookIds)) {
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
        for (VocabularyTopicStatRow row : repository.countTopicStats(userId, bookIds)) {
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
        return toSettingsDto(settings);
    }

    /**
     * 旧口径的「学习设置」入口：改当前 active 词书的计划。保留给既有前端调用，语义与新接口一致。
     */
    @PreAuthorize("hasRole('STUDENT')")
    @Transactional
    public VocabularySettingsDto updateSettings(VocabularySettingsRequest request) {
        UUID userId = requireStudentId();
        VocabularySettingsRow existing = settingsOf(userId);
        UUID bookId = existing.bookId();
        if (bookId == null) {
            throw VocabularyException.bookRequired();
        }
        VocabularySettingsRow row = applyPlan(userId, existing, request);
        repository.upsertSettings(row);
        return toSettingsDto(row);
    }

    /** 把请求体合并到已有计划上（规则集中在 {@link VocabularyPlanRules}）。 */
    VocabularySettingsRow applyPlan(
            UUID userId, VocabularySettingsRow existing, VocabularySettingsRequest request) {
        return VocabularyPlanRules.merge(userId, existing, request);
    }

    private static VocabularySettingsDto toSettingsDto(VocabularySettingsRow row) {
        return new VocabularySettingsDto(
                row.bookId() == null ? null : row.bookId().toString(),
                row.newPerDay(),
                row.reviewPerDay(),
                row.targetRetention(),
                row.listenEnabled(),
                row.spellingEnabled(),
                row.studyScope());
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

    /**
     * 当前学习计划。学员一本词书都没选时返回默认计划（bookId 为 null），而不是伪造一本书。
     */
    private VocabularySettingsRow settingsOf(UUID userId) {
        return repository.findSettings(userId).orElseGet(() -> new VocabularySettingsRow(
                userId,
                null,
                VocabularySettingsRow.DEFAULT_NEW_PER_DAY,
                VocabularySettingsRow.DEFAULT_REVIEW_PER_DAY,
                VocabularySettingsRow.DEFAULT_TARGET_RETENTION,
                VocabularySettingsRow.DEFAULT_LISTEN_ENABLED,
                VocabularySettingsRow.DEFAULT_SPELLING_ENABLED,
                VocabularySettingsRow.SCOPE_ALL,
                false,
                null,
                null,
                null));
    }

    /** 已选择的词书；一本都没有就拒绝，让前端去词书选择页。 */
    List<UUID> requireSelectedBooks(UUID userId) {
        List<UUID> bookIds = repository.findSelectedBookIds(userId);
        if (bookIds.isEmpty()) {
            throw VocabularyException.bookRequired();
        }
        return bookIds;
    }

    /**
     * 能生成学习任务的词书：先要有已选词书，再要这些书里至少有一个词。
     *
     * <p>选了空词书时不能"安静地返回空队列"——那样前端看起来像今天学完了，
     * 用户会以为任务已清空，实际是书里没词。必须明确报 {@code VOCABULARY_BOOK_EMPTY}，
     * 由前端给出"换一本词书"的出口。
     */
    List<UUID> requireStudyableBooks(UUID userId) {
        List<UUID> bookIds = requireSelectedBooks(userId);
        if (repository.countWordsInBooks(bookIds) == 0) {
            throw VocabularyException.bookEmpty();
        }
        return bookIds;
    }

    /** 队列模式：MIXED（默认）/ NEW（只学新词）/ REVIEW（只做复习）。 */
    private static String normalizeQueueMode(String raw) {
        String value = trimToNull(raw);
        if (value == null) {
            return "MIXED";
        }
        String upper = value.toUpperCase(Locale.ROOT);
        if ("MIXED".equals(upper) || "NEW".equals(upper) || "REVIEW".equals(upper)) {
            return upper;
        }
        throw AuthException.validation("mode", "Must be one of MIXED, NEW or REVIEW.");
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
