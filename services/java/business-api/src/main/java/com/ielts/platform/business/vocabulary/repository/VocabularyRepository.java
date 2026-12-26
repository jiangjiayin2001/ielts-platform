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

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Persistence port of the learner vocabulary slice. Every method that touches learner progress
 * takes the user id explicitly so ownership can never be inferred from request input alone.
 */
public interface VocabularyRepository {

    /** Words whose {@code next_review_at <= now}, ordered by next_review_at ascending. */
    List<VocabularyTodayRow> findDueWords(UUID userId, Instant now, int limit);

    /** Words without any progress row for this learner, ordered by word ascending. */
    List<VocabularyTodayRow> findNewWords(UUID userId, int limit);

    Optional<VocabularyWordRow> findWord(UUID wordId);

    Optional<VocabularyProgressRow> findProgress(UUID userId, UUID wordId);

    /** Inserts the row or updates stage/nextReviewAt/counters for the existing (user, word) pair. */
    void upsertProgress(VocabularyProgressRow progress);

    int countTotalWords();

    int countDue(UUID userId, Instant now);

    int countNew(UUID userId);

    /** Number of words the learner has ever reviewed (one progress row per word). */
    int countStarted(UUID userId);

    /** Words in progress but not yet mastered (stage below 5). */
    int countLearning(UUID userId);

    /** Words at stage 5. */
    int countMastered(UUID userId);

    /** Distinct words whose progress row was updated at or after {@code startOfDay} (UTC). */
    int countTodayReviewed(UUID userId, Instant startOfDay, Instant endOfDay);

    Optional<VocabularyFavoriteRow> findFavorite(UUID userId, UUID wordId);

    /** Inserts the favorite unless the same (user, word) pair already exists. */
    void insertFavoriteIfAbsent(VocabularyFavoriteRow favorite);

    int deleteFavorite(UUID userId, UUID wordId);

    /** Favorites of this learner ordered by created_at descending, bounded by {@code limit}. */
    List<VocabularyFavoriteItemRow> findFavorites(UUID userId, int limit);

    int countFavorites(UUID userId);

    /**
     * 生词本：只包含该学员收藏的词，最近收藏的在前。
     *
     * <p>{@code folderId} 非空时只返回该分类里的收藏；{@code unfiledOnly} 为 true 时只返回未分类。
     * 两者互斥，调用方保证不会同时传。
     */
    List<VocabularyNotebookRow> findNotebook(UUID userId, int limit, UUID folderId, boolean unfiledOnly);

    int countNotebook(UUID userId, UUID folderId, boolean unfiledOnly);

    // --- T60 生词本分类 ---

    List<VocabularyFolderSummaryRow> findFolderSummaries(UUID userId);

    Optional<VocabularyFolderRow> findFolder(UUID userId, UUID folderId);

    boolean folderNameExists(UUID userId, String name, UUID excludeFolderId);

    int nextFolderSortOrder(UUID userId);

    void insertFolder(VocabularyFolderRow folder);

    int updateFolderName(UUID userId, UUID folderId, String name);

    int deleteFolder(UUID userId, UUID folderId);

    int updateFavoriteFolder(UUID userId, UUID wordId, UUID folderId);

    /** 在给定的一批词里，找出该学员已收藏的词（学习卡显示收藏状态用）。 */
    Set<UUID> findFavoritedWordIds(UUID userId, List<UUID> wordIds);

    // --- T57 FSRS study ---

    Optional<VocabularyReviewRow> findReview(UUID userId, UUID wordId);

    /** Inserts the review row or updates the FSRS fields for the existing (user, word) pair. */
    void upsertReview(VocabularyReviewRow review);

    /** V33: appends one answered-card log row (weekly / monthly report aggregation). */
    void insertAnswerLog(VocabularyAnswerLogRow log);

    /** The active book's learning plan (the one the learner is studying), if any. */
    Optional<VocabularySettingsRow> findSettings(UUID userId);

    /** One added book's learning plan, if the learner has added that book. */
    Optional<VocabularySettingsRow> findBookSettings(UUID userId, UUID bookId);

    /** Every book the learner has added, each with its own plan. */
    List<VocabularySettingsRow> findUserSettings(UUID userId);

    /** Inserts or updates one book's learning plan (keyed by user + book). */
    void upsertSettings(VocabularySettingsRow settings);

    /** Removes one added book; callers are responsible for re-activating another book. */
    int removeBook(UUID userId, UUID bookId);

    /** Due reviews joined with word metadata, ordered by due_at ascending. */
    List<VocabularyStudyWordRow> findDueReviewWords(UUID userId, Instant now, int limit);

    /** Words never reviewed by this learner, ordered by cefr then word ascending. */
    List<VocabularyStudyWordRow> findNewStudyWords(UUID userId, int limit, UUID bookId);

    /**
     * 每日复习抽词（只在已选词书范围内）：已学过的词里先取今天到期的，其余按 {@code seed}
     * （建议用当天的 epochDay）打散，保证同一天重复打开拿到的是同一批词。
     */
    List<VocabularyStudyWordRow> findReviewWords(
            UUID userId, List<UUID> bookIds, Instant now, long seed, int limit);

    /** Same-topic wrong words first, then other words, excluding the given ids. */
    List<VocabularyDistractorRow> findDistractors(
            UUID wordId,
            String topic,
            List<UUID> excludeWordIds,
            int limit
    );

    int countReviews(UUID userId);

    /** Reviews whose state is REVIEW and stability is at least 21 days. */
    int countMasteredReviews(UUID userId);

    int countDueReviews(UUID userId, Instant now);

    int countReviewsCreatedBetween(UUID userId, Instant start, Instant end);

    /** 按状态统计；bookIds 为已选词书范围，空集合表示没有可统计的范围（不跨书混淆）。 */
    List<VocabularyStateCountRow> countReviewsByState(UUID userId, List<UUID> bookIds);

    /** 按标签统计掌握情况；bookIds 同上。 */
    List<VocabularyTopicStatRow> countTopicStats(UUID userId, List<UUID> bookIds);

    List<Instant> findLastReviewTimes(UUID userId);

    String findUserTimezone(UUID userId);

    List<VocabularyStudyWordRow> findLibraryWords(
            String pattern,
            String tag,
            String cefr,
            UUID userId,
            UUID bookId,
            int limit,
            long offset
    );

    long countLibraryWords(String pattern, String tag, String cefr, UUID bookId);

    // --- V31 动态标签与词书 ---

    /** Tag dictionary with word counts, ordered by sort_order then name. */
    List<VocabularyTagRow> findTags();

    Optional<VocabularyTagRow> findTag(UUID tagId);

    Optional<UUID> findTagIdByName(String name);

    void insertTag(UUID tagId, String name, int sortOrder);

    /** Next sort order for a newly created tag (last position). */
    int nextTagSortOrder();

    int updateTagName(UUID tagId, String name);

    int deleteTag(UUID tagId);

    /** Tag names per word, for rendering card chips without an extra request per word. */
    Map<UUID, List<String>> findTagNamesByWordIds(Collection<UUID> wordIds);

    /** Replaces all tag links of one word; unknown tag names are created on the fly. */
    void replaceWordTags(UUID wordId, List<String> tagNames);

    List<VocabularyBookRow> findBooks();

    Optional<UUID> findBookId(UUID bookId);

    /** The book the learner is currently studying, if any. */
    Optional<UUID> findActiveBookId(UUID userId);

    /**
     * 学员当前有效的学习词书：只认「已选择且被设为 active」的那本。
     *
     * <p>刻意不再回落到「sort_order 最小的词书」：没选书就该由上层返回 {@code NO_BOOK}
     * 并把用户带到词书选择页，而不是擅自拿一本没选过的书开始出题。
     */
    Optional<UUID> findEffectiveBookId(UUID userId);

    /** 学员已选择（vocab_settings 有行）的全部词书，按选择时间升序。 */
    List<UUID> findSelectedBookIds(UUID userId);

    /** 每本书 + 该学员的累计进度（learned / mastered / due）。 */
    List<VocabularyBookStatRow> findBookStats(UUID userId, Instant now, double masteryStability);

    /** 某本书今天已消耗的配额：kind = NEW 数新学词，否则数复习词。 */
    int countBookDayProgress(UUID userId, UUID bookId, String kind, Instant dayStart, Instant dayEnd);

    /** 指定词书范围内的到期复习词。 */
    List<VocabularyStudyWordRow> findDueReviewWordsInBooks(
            UUID userId, List<UUID> bookIds, Instant now, int limit, boolean masteredOnly);

    /** 指定词书范围内、该学员从未学过的词（按 scope 过滤）。 */
    List<VocabularyStudyWordRow> findNewStudyWordsInBooks(
            UUID userId, List<UUID> bookIds, int limit, String scope);

    /** 指定词书范围内的错词（答错过且今天不到期，避免与复习队列重复）。 */
    List<VocabularyStudyWordRow> findMistakeWordsInBooks(
            UUID userId, List<UUID> bookIds, Instant now, int limit);

    int countNewStudyWordsInBooks(UUID userId, List<UUID> bookIds, String scope);

    int countDueReviewsInBooks(UUID userId, List<UUID> bookIds, Instant now);

    int countMistakeWordsInBooks(UUID userId, List<UUID> bookIds);

    int countLearnedInBooks(UUID userId, List<UUID> bookIds);

    int countWordsInBooks(List<UUID> bookIds);

    int countMasteredInBooks(UUID userId, List<UUID> bookIds);

    int countLearnedBetween(UUID userId, List<UUID> bookIds, Instant start, Instant end);

    /** 取消选择除 bookIds 之外的词书；不动学习流水。 */
    int deselectBooksExcept(UUID userId, List<UUID> bookIds);

    /** Marks one added book as active and clears the flag on the learner's other books. */
    int activateBook(UUID userId, UUID bookId);

    // ---- 学员自建词书（T71）：写操作按「owner + 非内置」限定，返回受影响行数。 ----

    /** 按 id 取整本词书（含词数），不存在返回空。 */
    Optional<VocabularyBookRow> findBookById(UUID bookId);

    /** 建一本自建词书；slug 由 service 生成，sortOrder 由 service 取「当前最大值 + 步长」。 */
    int createCustomBook(
            UUID bookId, String slug, String name, String description,
            String level, String examType, int sortOrder, UUID ownerUserId);

    /** 该学员已建了几本，用于数量上限校验。 */
    int countOwnedBooks(UUID ownerUserId);

    /** 该学员是否已有同名词书（大小写不敏感），用于给出 409。 */
    int countOwnedBookName(UUID ownerUserId, String name);

    int nextBookSortOrder();

    /** 改名/改简介/改难度/改考试类型；不是自己的书返回 0。 */
    int updateCustomBook(
            UUID bookId, UUID ownerUserId, String name, String description,
            String level, String examType);

    /** 删书前清理 vocab_settings（该表 book_id 无外键，不会级联）。 */
    int deleteSettingsForBook(UUID bookId);

    /** 删自建书；不是自己的书返回 0。vocab_book_words 由外键级联删除。 */
    int deleteCustomBook(UUID bookId, UUID ownerUserId);

    /** 往自建书里加一个词；已存在则忽略。 */
    int addWordToBook(UUID bookId, UUID wordId, int seq);

    int removeWordFromBook(UUID bookId, UUID wordId);

    int countBookWords(UUID bookId);

    int maxBookWordSeq(UUID bookId);

    /** 返回入参里真实存在于 vocab_words 的 id，用于剔除无效词。 */
    List<UUID> findExistingWordIds(List<UUID> wordIds);

    /** 自建书里的词（按 seq 排序，可按拼写过滤），供「我的词书」抽屉展示。 */
    List<VocabularyCustomBookWordRow> findCustomBookWords(UUID bookId, String keyword, int limit);
}
