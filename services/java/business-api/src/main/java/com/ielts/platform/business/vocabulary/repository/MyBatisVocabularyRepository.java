package com.ielts.platform.business.vocabulary.repository;

import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyBookStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyCustomBookWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyDistractorRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteItemRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFolderRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFolderSummaryRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMastery;
import com.ielts.platform.business.vocabulary.domain.VocabularyNotebookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyReviewRow;
import com.ielts.platform.business.vocabulary.domain.VocabularySettingsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStateCountRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyStudyWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTopicStatRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordTagRow;
import com.ielts.platform.business.vocabulary.mapper.VocabularyMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link VocabularyRepository}; SQL lives in
 * {@code mappers/vocabulary/VocabularyMapper.xml}.
 */
@Repository
public class MyBatisVocabularyRepository implements VocabularyRepository {

    /** 「已掌握」的唯一阈值来源，SQL 侧也由参数传入。 */
    private static final double MASTERY_STABILITY = VocabularyMastery.STABILITY_DAYS;

    private final VocabularyMapper mapper;

    public MyBatisVocabularyRepository(VocabularyMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<VocabularyTodayRow> findDueWords(UUID userId, Instant now, int limit) {
        return mapper.selectDueWords(userId.toString(), now, limit);
    }

    @Override
    public List<VocabularyTodayRow> findNewWords(UUID userId, int limit) {
        return mapper.selectNewWords(userId.toString(), limit);
    }

    @Override
    public Optional<VocabularyWordRow> findWord(UUID wordId) {
        return Optional.ofNullable(mapper.selectWord(wordId.toString()));
    }

    @Override
    public Optional<VocabularyProgressRow> findProgress(UUID userId, UUID wordId) {
        return Optional.ofNullable(mapper.selectProgress(userId.toString(), wordId.toString()));
    }

    @Override
    public void upsertProgress(VocabularyProgressRow progress) {
        mapper.upsertProgress(
                progress.id().toString(),
                progress.userId().toString(),
                progress.wordId().toString(),
                progress.stage(),
                progress.nextReviewAt(),
                progress.correctCount(),
                progress.wrongCount(),
                progress.lastResult(),
                progress.createdAt(),
                progress.updatedAt());
    }

    @Override
    public int countTotalWords() {
        return mapper.countTotalWords();
    }

    @Override
    public int countDue(UUID userId, Instant now) {
        return mapper.countDue(userId.toString(), now);
    }

    @Override
    public int countNew(UUID userId) {
        return mapper.countNew(userId.toString());
    }

    @Override
    public int countStarted(UUID userId) {
        return mapper.countStarted(userId.toString());
    }

    @Override
    public int countLearning(UUID userId) {
        return mapper.countLearning(userId.toString());
    }

    @Override
    public int countMastered(UUID userId) {
        return mapper.countMastered(userId.toString());
    }

    @Override
    public int countTodayReviewed(UUID userId, Instant startOfDay, Instant endOfDay) {
        return mapper.countTodayReviewed(userId.toString(), startOfDay, endOfDay);
    }

    @Override
    public Optional<VocabularyFavoriteRow> findFavorite(UUID userId, UUID wordId) {
        return Optional.ofNullable(mapper.selectFavorite(userId.toString(), wordId.toString()));
    }

    @Override
    public void insertFavoriteIfAbsent(VocabularyFavoriteRow favorite) {
        mapper.insertFavorite(
                favorite.id().toString(),
                favorite.userId().toString(),
                favorite.wordId().toString(),
                favorite.note(),
                favorite.createdAt());
    }

    @Override
    public int deleteFavorite(UUID userId, UUID wordId) {
        return mapper.deleteFavorite(userId.toString(), wordId.toString());
    }

    @Override
    public List<VocabularyFavoriteItemRow> findFavorites(UUID userId, int limit) {
        return mapper.selectFavorites(userId.toString(), limit);
    }

    @Override
    public int countFavorites(UUID userId) {
        return mapper.countFavorites(userId.toString());
    }

    @Override
    public List<VocabularyNotebookRow> findNotebook(UUID userId, int limit, UUID folderId, boolean unfiledOnly) {
        return mapper.selectNotebook(
                userId.toString(),
                limit,
                folderId == null ? null : folderId.toString(),
                unfiledOnly);
    }

    @Override
    public int countNotebook(UUID userId, UUID folderId, boolean unfiledOnly) {
        return mapper.countNotebook(
                userId.toString(),
                folderId == null ? null : folderId.toString(),
                unfiledOnly);
    }

    @Override
    public List<VocabularyFolderSummaryRow> findFolderSummaries(UUID userId) {
        return mapper.selectFolderSummaries(userId.toString());
    }

    @Override
    public Optional<VocabularyFolderRow> findFolder(UUID userId, UUID folderId) {
        return Optional.ofNullable(mapper.selectFolder(userId.toString(), folderId.toString()));
    }

    @Override
    public boolean folderNameExists(UUID userId, String name, UUID excludeFolderId) {
        return mapper.countFolderByName(
                userId.toString(),
                name,
                excludeFolderId == null ? null : excludeFolderId.toString()) > 0;
    }

    @Override
    public int nextFolderSortOrder(UUID userId) {
        return mapper.selectNextFolderSortOrder(userId.toString());
    }

    @Override
    public void insertFolder(VocabularyFolderRow folder) {
        mapper.insertFolder(
                folder.id().toString(),
                folder.userId().toString(),
                folder.name(),
                folder.sortOrder(),
                folder.createdAt());
    }

    @Override
    public int updateFolderName(UUID userId, UUID folderId, String name) {
        return mapper.updateFolderName(userId.toString(), folderId.toString(), name);
    }

    @Override
    public int deleteFolder(UUID userId, UUID folderId) {
        return mapper.deleteFolder(userId.toString(), folderId.toString());
    }

    @Override
    public int updateFavoriteFolder(UUID userId, UUID wordId, UUID folderId) {
        return mapper.updateFavoriteFolder(
                userId.toString(),
                wordId.toString(),
                folderId == null ? null : folderId.toString());
    }

    @Override
    public Set<UUID> findFavoritedWordIds(UUID userId, List<UUID> wordIds) {
        if (wordIds == null || wordIds.isEmpty()) {
            return Set.of();
        }
        List<String> ids = wordIds.stream().map(UUID::toString).toList();
        return mapper.selectFavoritedWordIds(userId.toString(), ids).stream()
                .map(UUID::fromString)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    @Override
    public Optional<VocabularyReviewRow> findReview(UUID userId, UUID wordId) {
        return Optional.ofNullable(mapper.selectReview(userId.toString(), wordId.toString()));
    }

    @Override
    public void upsertReview(VocabularyReviewRow review) {
        mapper.upsertReview(
                review.id().toString(),
                review.userId().toString(),
                review.wordId().toString(),
                review.state(),
                review.stability(),
                review.difficulty(),
                review.reps(),
                review.lapses(),
                review.wrongCount(),
                review.correctStreak(),
                review.lastWrongAt(),
                review.lastReviewAt(),
                review.dueAt(),
                review.createdAt(),
                review.updatedAt());
    }

    @Override
    public void insertAnswerLog(VocabularyAnswerLogRow log) {
        mapper.insertAnswerLog(
                log.id().toString(),
                log.userId().toString(),
                log.wordId().toString(),
                log.mode(),
                log.rating(),
                log.correct(),
                log.elapsedMs(),
                log.answeredAt());
    }

    @Override
    public Optional<VocabularySettingsRow> findSettings(UUID userId) {
        return Optional.ofNullable(mapper.selectSettings(userId.toString()));
    }

    @Override
    public Optional<VocabularySettingsRow> findBookSettings(UUID userId, UUID bookId) {
        return Optional.ofNullable(mapper.selectBookSettings(userId.toString(), bookId.toString()));
    }

    @Override
    public List<VocabularySettingsRow> findUserSettings(UUID userId) {
        return mapper.selectUserSettings(userId.toString());
    }

    @Override
    public void upsertSettings(VocabularySettingsRow settings) {
        mapper.upsertSettings(
                settings.userId().toString(),
                settings.bookId() == null ? null : settings.bookId().toString(),
                settings.newPerDay(),
                settings.reviewPerDay(),
                settings.targetRetention(),
                settings.listenEnabled(),
                settings.spellingEnabled(),
                settings.studyScope(),
                settings.active(),
                settings.selectedAt(),
                settings.createdAt(),
                settings.updatedAt());
    }

    @Override
    public int removeBook(UUID userId, UUID bookId) {
        return mapper.removeBook(userId.toString(), bookId.toString());
    }

    @Override
    public List<VocabularyStudyWordRow> findDueReviewWords(UUID userId, Instant now, int limit) {
        return mapper.selectDueReviewWords(userId.toString(), now, limit);
    }

    @Override
    public List<VocabularyStudyWordRow> findNewStudyWords(UUID userId, int limit, UUID bookId) {
        return mapper.selectNewStudyWords(
                userId.toString(), limit, bookId == null ? null : bookId.toString());
    }

    @Override
    public List<VocabularyStudyWordRow> findReviewWords(
            UUID userId, List<UUID> bookIds, Instant now, long seed, int limit) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }
        return mapper.selectReviewWords(userId.toString(), toStrings(bookIds), now, seed, limit);
    }

    @Override
    public List<VocabularyDistractorRow> findDistractors(
            UUID wordId,
            String topic,
            List<UUID> excludeWordIds,
            int limit
    ) {
        List<String> excludes = excludeWordIds == null
                ? List.of()
                : excludeWordIds.stream().map(UUID::toString).toList();
        return mapper.selectDistractors(wordId.toString(), topic, excludes, limit);
    }

    @Override
    public int countReviews(UUID userId) {
        return mapper.countReviews(userId.toString());
    }

    @Override
    public int countMasteredReviews(UUID userId) {
        return mapper.countMasteredReviews(userId.toString());
    }

    @Override
    public int countDueReviews(UUID userId, Instant now) {
        return mapper.countDueReviews(userId.toString(), now);
    }

    @Override
    public int countReviewsCreatedBetween(UUID userId, Instant start, Instant end) {
        return mapper.countReviewsCreatedBetween(userId.toString(), start, end);
    }

    @Override
    public List<VocabularyStateCountRow> countReviewsByState(UUID userId, List<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }
        return mapper.countReviewsByState(userId.toString(), bookIds.stream().map(UUID::toString).toList());
    }

    @Override
    public List<VocabularyTopicStatRow> countTopicStats(UUID userId, List<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }
        return mapper.countTopicStats(
                userId.toString(),
                bookIds.stream().map(UUID::toString).toList(),
                MASTERY_STABILITY);
    }

    @Override
    public List<Instant> findLastReviewTimes(UUID userId) {
        return mapper.selectLastReviewTimes(userId.toString());
    }

    @Override
    public String findUserTimezone(UUID userId) {
        return mapper.selectUserTimezone(userId.toString());
    }

    @Override
    public List<VocabularyStudyWordRow> findLibraryWords(
            String pattern,
            String tag,
            String cefr,
            UUID userId,
            UUID bookId,
            int limit,
            long offset
    ) {
        return mapper.selectLibraryWords(
                pattern,
                tag,
                cefr,
                userId.toString(),
                bookId == null ? null : bookId.toString(),
                limit,
                offset);
    }

    @Override
    public long countLibraryWords(String pattern, String tag, String cefr, UUID bookId) {
        return mapper.countLibraryWords(
                pattern, tag, cefr, bookId == null ? null : bookId.toString());
    }

    // --- V31 动态标签与词书 ---

    @Override
    public List<VocabularyTagRow> findTags() {
        return mapper.selectTags();
    }

    @Override
    public Optional<VocabularyTagRow> findTag(UUID tagId) {
        return Optional.ofNullable(mapper.selectTag(tagId.toString()));
    }

    @Override
    public Optional<UUID> findTagIdByName(String name) {
        return Optional.ofNullable(mapper.selectTagIdByName(name)).map(UUID::fromString);
    }

    @Override
    public void insertTag(UUID tagId, String name, int sortOrder) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        mapper.insertTag(tagId.toString(), name, sortOrder, now, now);
    }

    @Override
    public int nextTagSortOrder() {
        return mapper.selectNextTagSortOrder();
    }

    @Override
    public int updateTagName(UUID tagId, String name) {
        return mapper.updateTagName(
                tagId.toString(), name, Instant.now().truncatedTo(ChronoUnit.MILLIS));
    }

    @Override
    public int deleteTag(UUID tagId) {
        return mapper.deleteTag(tagId.toString());
    }

    @Override
    public Map<UUID, List<String>> findTagNamesByWordIds(Collection<UUID> wordIds) {
        if (wordIds == null || wordIds.isEmpty()) {
            return Map.of();
        }
        List<String> ids = wordIds.stream().distinct().map(UUID::toString).toList();
        Map<UUID, List<String>> result = new LinkedHashMap<>();
        for (VocabularyWordTagRow row : mapper.selectWordTags(ids)) {
            result.computeIfAbsent(row.wordId(), key -> new ArrayList<>()).add(row.name());
        }
        return result;
    }

    @Override
    @Transactional
    public void replaceWordTags(UUID wordId, List<String> tagNames) {
        mapper.deleteWordTags(wordId.toString());
        if (tagNames == null || tagNames.isEmpty()) {
            return;
        }
        for (String name : tagNames) {
            UUID tagId = findTagIdByName(name).orElseGet(() -> {
                UUID created = UUID.randomUUID();
                insertTag(created, name, mapper.selectNextTagSortOrder());
                return created;
            });
            mapper.insertWordTag(wordId.toString(), tagId.toString());
        }
    }

    @Override
    public List<VocabularyBookRow> findBooks() {
        return mapper.selectBooks();
    }

    @Override
    public Optional<UUID> findBookId(UUID bookId) {
        return Optional.ofNullable(mapper.selectBookId(bookId.toString())).map(UUID::fromString);
    }

    @Override
    public Optional<UUID> findActiveBookId(UUID userId) {
        return Optional.ofNullable(mapper.selectActiveBookId(userId.toString()))
                .map(UUID::fromString);
    }

    @Override
    public Optional<UUID> findEffectiveBookId(UUID userId) {
        // 只认已选且被设为 active 的书；不再回落默认词书，否则「没选书也能学」永远堵不住。
        return findActiveBookId(userId);
    }

    @Override
    public List<UUID> findSelectedBookIds(UUID userId) {
        return mapper.selectSelectedBookIds(userId.toString()).stream().map(UUID::fromString).toList();
    }

    @Override
    public List<VocabularyBookStatRow> findBookStats(UUID userId, Instant now, double masteryStability) {
        return mapper.selectBookStats(userId.toString(), userId.toString(), now, masteryStability);
    }

    @Override
    public int countBookDayProgress(
            UUID userId, UUID bookId, String kind, Instant dayStart, Instant dayEnd) {
        return mapper.countBookDayProgress(
                userId.toString(), bookId.toString(), kind, dayStart, dayEnd);
    }

    @Override
    public List<VocabularyStudyWordRow> findDueReviewWordsInBooks(
            UUID userId, List<UUID> bookIds, Instant now, int limit, boolean masteredOnly) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }
        return mapper.selectDueReviewWordsInBooks(
                userId.toString(), toStrings(bookIds), now, limit, masteredOnly, MASTERY_STABILITY);
    }

    @Override
    public List<VocabularyStudyWordRow> findNewStudyWordsInBooks(
            UUID userId, List<UUID> bookIds, int limit, String scope) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }
        return mapper.selectNewStudyWordsInBooks(
                userId.toString(), toStrings(bookIds), limit, scope);
    }

    @Override
    public List<VocabularyStudyWordRow> findMistakeWordsInBooks(
            UUID userId, List<UUID> bookIds, Instant now, int limit) {
        if (bookIds == null || bookIds.isEmpty()) {
            return List.of();
        }
        return mapper.selectMistakeWordsInBooks(userId.toString(), toStrings(bookIds), now, limit);
    }

    @Override
    public int countNewStudyWordsInBooks(UUID userId, List<UUID> bookIds, String scope) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        return mapper.countNewStudyWordsInBooks(userId.toString(), toStrings(bookIds), scope);
    }

    @Override
    public int countDueReviewsInBooks(UUID userId, List<UUID> bookIds, Instant now) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        return mapper.countDueReviewsInBooks(userId.toString(), toStrings(bookIds), now);
    }

    @Override
    public int countMistakeWordsInBooks(UUID userId, List<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        return mapper.countMistakeWordsInBooks(userId.toString(), toStrings(bookIds));
    }

    @Override
    public int countWordsInBooks(List<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        return mapper.countWordsInBooks(toStrings(bookIds));
    }

    @Override
    public int countLearnedInBooks(UUID userId, List<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        return mapper.countLearnedInBooks(userId.toString(), toStrings(bookIds));
    }

    @Override
    public int countMasteredInBooks(UUID userId, List<UUID> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        return mapper.countMasteredInBooks(
                userId.toString(), toStrings(bookIds), MASTERY_STABILITY);
    }

    @Override
    public int countLearnedBetween(UUID userId, List<UUID> bookIds, Instant start, Instant end) {
        if (bookIds == null || bookIds.isEmpty()) {
            return 0;
        }
        return mapper.countLearnedBetween(userId.toString(), toStrings(bookIds), start, end);
    }

    @Override
    public int deselectBooksExcept(UUID userId, List<UUID> bookIds) {
        return mapper.deselectBooksExcept(userId.toString(), toStrings(bookIds));
    }

    private static List<String> toStrings(Collection<UUID> ids) {
        List<String> out = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            out.add(id.toString());
        }
        return out;
    }

    @Override
    public int activateBook(UUID userId, UUID bookId) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return mapper.activateBook(userId.toString(), bookId.toString(), now);
    }

    // ---- 学员自建词书（T71） ----

    @Override
    public Optional<VocabularyBookRow> findBookById(UUID bookId) {
        return Optional.ofNullable(mapper.selectBookById(bookId.toString()));
    }

    @Override
    public int createCustomBook(
            UUID bookId, String slug, String name, String description,
            String level, String examType, int sortOrder, UUID ownerUserId) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return mapper.insertCustomBook(
                bookId.toString(), slug, name, description, level, examType,
                /* source */ null, sortOrder, ownerUserId.toString(), now);
    }

    @Override
    public int countOwnedBooks(UUID ownerUserId) {
        return mapper.countOwnedBooks(ownerUserId.toString());
    }

    @Override
    public int countOwnedBookName(UUID ownerUserId, String name) {
        return mapper.countOwnedBookName(ownerUserId.toString(), name);
    }

    @Override
    public int nextBookSortOrder() {
        return mapper.selectNextBookSortOrder();
    }

    @Override
    public int updateCustomBook(
            UUID bookId, UUID ownerUserId, String name, String description,
            String level, String examType) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return mapper.updateCustomBook(
                bookId.toString(), ownerUserId.toString(), name, description, level, examType, now);
    }

    @Override
    public int deleteSettingsForBook(UUID bookId) {
        return mapper.deleteSettingsForBook(bookId.toString());
    }

    @Override
    public int deleteCustomBook(UUID bookId, UUID ownerUserId) {
        return mapper.deleteCustomBook(bookId.toString(), ownerUserId.toString());
    }

    @Override
    public int addWordToBook(UUID bookId, UUID wordId, int seq) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        return mapper.insertBookWord(bookId.toString(), wordId.toString(), seq, now);
    }

    @Override
    public int removeWordFromBook(UUID bookId, UUID wordId) {
        return mapper.deleteBookWord(bookId.toString(), wordId.toString());
    }

    @Override
    public int countBookWords(UUID bookId) {
        return mapper.countWordsInBook(bookId.toString());
    }

    @Override
    public int maxBookWordSeq(UUID bookId) {
        return mapper.selectMaxBookWordSeq(bookId.toString());
    }

    @Override
    public List<UUID> findExistingWordIds(List<UUID> wordIds) {
        if (wordIds == null || wordIds.isEmpty()) {
            return List.of();
        }
        List<UUID> out = new ArrayList<>();
        for (String raw : mapper.selectExistingWordIds(toStrings(wordIds))) {
            out.add(UUID.fromString(raw));
        }
        return out;
    }

    @Override
    public List<VocabularyCustomBookWordRow> findCustomBookWords(
            UUID bookId, String keyword, int limit) {
        return mapper.selectCustomBookWords(bookId.toString(), keyword, limit);
    }
}
