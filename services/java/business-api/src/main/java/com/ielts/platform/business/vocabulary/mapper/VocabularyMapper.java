package com.ielts.platform.business.vocabulary.mapper;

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
import com.ielts.platform.business.vocabulary.domain.VocabularyWordTagRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Native MyBatis mapper for the learner vocabulary slice (ADR 0007: no MyBatis-Plus). All SQL
 * lives in {@code classpath:mappers/vocabulary/VocabularyMapper.xml} with enumerated columns and
 * bound parameters.
 */
@Mapper
public interface VocabularyMapper {

    List<VocabularyTodayRow> selectDueWords(
            @Param("userId") String userId,
            @Param("now") Instant now,
            @Param("limit") int limit
    );

    List<VocabularyTodayRow> selectNewWords(
            @Param("userId") String userId,
            @Param("limit") int limit
    );

    VocabularyWordRow selectWord(@Param("id") String id);

    VocabularyProgressRow selectProgress(
            @Param("userId") String userId,
            @Param("wordId") String wordId
    );

    int upsertProgress(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("wordId") String wordId,
            @Param("stage") int stage,
            @Param("nextReviewAt") Instant nextReviewAt,
            @Param("correctCount") int correctCount,
            @Param("wrongCount") int wrongCount,
            @Param("lastResult") String lastResult,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    int countTotalWords();

    int countDue(
            @Param("userId") String userId,
            @Param("now") Instant now
    );

    int countNew(@Param("userId") String userId);

    int countStarted(@Param("userId") String userId);

    int countLearning(@Param("userId") String userId);

    int countMastered(@Param("userId") String userId);

    int countTodayReviewed(
            @Param("userId") String userId,
            @Param("startOfDay") Instant startOfDay,
            @Param("endOfDay") Instant endOfDay
    );

    VocabularyFavoriteRow selectFavorite(
            @Param("userId") String userId,
            @Param("wordId") String wordId
    );

    int insertFavorite(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("wordId") String wordId,
            @Param("note") String note,
            @Param("createdAt") Instant createdAt
    );

    int deleteFavorite(
            @Param("userId") String userId,
            @Param("wordId") String wordId
    );

    List<VocabularyFavoriteItemRow> selectFavorites(
            @Param("userId") String userId,
            @Param("limit") int limit
    );

    int countFavorites(@Param("userId") String userId);

    List<VocabularyNotebookRow> selectNotebook(
            @Param("userId") String userId,
            @Param("limit") int limit,
            @Param("folderId") String folderId,
            @Param("unfiledOnly") boolean unfiledOnly
    );

    int countNotebook(
            @Param("userId") String userId,
            @Param("folderId") String folderId,
            @Param("unfiledOnly") boolean unfiledOnly
    );

    // --- T60 生词本分类 ---

    List<VocabularyFolderSummaryRow> selectFolderSummaries(@Param("userId") String userId);

    VocabularyFolderRow selectFolder(
            @Param("userId") String userId,
            @Param("folderId") String folderId
    );

    int countFolderByName(
            @Param("userId") String userId,
            @Param("name") String name,
            @Param("excludeFolderId") String excludeFolderId
    );

    int selectNextFolderSortOrder(@Param("userId") String userId);

    int insertFolder(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("name") String name,
            @Param("sortOrder") int sortOrder,
            @Param("createdAt") Instant createdAt
    );

    int updateFolderName(
            @Param("userId") String userId,
            @Param("folderId") String folderId,
            @Param("name") String name
    );

    int deleteFolder(
            @Param("userId") String userId,
            @Param("folderId") String folderId
    );

    int updateFavoriteFolder(
            @Param("userId") String userId,
            @Param("wordId") String wordId,
            @Param("folderId") String folderId
    );

    List<String> selectFavoritedWordIds(
            @Param("userId") String userId,
            @Param("wordIds") List<String> wordIds
    );

    VocabularyReviewRow selectReview(
            @Param("userId") String userId,
            @Param("wordId") String wordId
    );

    int upsertReview(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("wordId") String wordId,
            @Param("state") String state,
            @Param("stability") double stability,
            @Param("difficulty") double difficulty,
            @Param("reps") int reps,
            @Param("lapses") int lapses,
            @Param("wrongCount") int wrongCount,
            @Param("correctStreak") int correctStreak,
            @Param("lastWrongAt") Instant lastWrongAt,
            @Param("lastReviewAt") Instant lastReviewAt,
            @Param("dueAt") Instant dueAt,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    /** V33：记录一次作答流水（学习周报 / 月报按天聚合用）。 */
    int insertAnswerLog(
            @Param("id") String id,
            @Param("userId") String userId,
            @Param("wordId") String wordId,
            @Param("mode") String mode,
            @Param("rating") String rating,
            @Param("correct") boolean correct,
            @Param("elapsedMs") Integer elapsedMs,
            @Param("answeredAt") Instant answeredAt
    );

    VocabularySettingsRow selectSettings(@Param("userId") String userId);

    VocabularySettingsRow selectBookSettings(
            @Param("userId") String userId,
            @Param("bookId") String bookId
    );

    List<VocabularySettingsRow> selectUserSettings(@Param("userId") String userId);

    int upsertSettings(
            @Param("userId") String userId,
            @Param("bookId") String bookId,
            @Param("newPerDay") int newPerDay,
            @Param("reviewPerDay") int reviewPerDay,
            @Param("targetRetention") double targetRetention,
            @Param("listenEnabled") boolean listenEnabled,
            @Param("spellingEnabled") boolean spellingEnabled,
            @Param("studyScope") String studyScope,
            @Param("active") boolean active,
            @Param("selectedAt") Instant selectedAt,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    int removeBook(
            @Param("userId") String userId,
            @Param("bookId") String bookId
    );

    List<VocabularyStudyWordRow> selectDueReviewWords(
            @Param("userId") String userId,
            @Param("now") Instant now,
            @Param("limit") int limit
    );

    List<VocabularyStudyWordRow> selectNewStudyWords(
            @Param("userId") String userId,
            @Param("limit") int limit,
            @Param("bookId") String bookId
    );

    /** 每日复习抽词：学了有复习记录的词里，先取今天到期的，其余按当天种子打散。 */
    List<VocabularyStudyWordRow> selectReviewWords(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("now") Instant now,
            @Param("seed") long seed,
            @Param("limit") int limit
    );

    List<VocabularyDistractorRow> selectDistractors(
            @Param("wordId") String wordId,
            @Param("topic") String topic,
            @Param("excludeIds") List<String> excludeIds,
            @Param("limit") int limit
    );

    int countReviews(@Param("userId") String userId);

    int countMasteredReviews(@Param("userId") String userId);

    int countDueReviews(
            @Param("userId") String userId,
            @Param("now") Instant now
    );

    int countReviewsCreatedBetween(
            @Param("userId") String userId,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    /** 按学习状态统计词量；bookIds 非空时只统计这些词书内的词（进度隔离）。 */
    List<VocabularyStateCountRow> countReviewsByState(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds
    );

    /** 按标签统计掌握情况；bookIds 非空时只统计这些词书内的词（进度隔离）。 */
    List<VocabularyTopicStatRow> countTopicStats(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("masteryStability") double masteryStability
    );

    List<Instant> selectLastReviewTimes(@Param("userId") String userId);

    String selectUserTimezone(@Param("userId") String userId);

    List<VocabularyStudyWordRow> selectLibraryWords(
            @Param("pattern") String pattern,
            @Param("tag") String tag,
            @Param("cefr") String cefr,
            @Param("userId") String userId,
            @Param("bookId") String bookId,
            @Param("limit") int limit,
            @Param("offset") long offset
    );

    long countLibraryWords(
            @Param("pattern") String pattern,
            @Param("tag") String tag,
            @Param("cefr") String cefr,
            @Param("bookId") String bookId
    );

    // --- V31 动态标签与词书 ---

    List<VocabularyTagRow> selectTags();

    VocabularyTagRow selectTag(@Param("tagId") String tagId);

    String selectTagIdByName(@Param("name") String name);

    int insertTag(
            @Param("id") String id,
            @Param("name") String name,
            @Param("sortOrder") int sortOrder,
            @Param("createdAt") Instant createdAt,
            @Param("updatedAt") Instant updatedAt
    );

    int updateTagName(
            @Param("tagId") String tagId,
            @Param("name") String name,
            @Param("updatedAt") Instant updatedAt
    );

    int deleteTag(@Param("tagId") String tagId);

    List<VocabularyWordTagRow> selectWordTags(@Param("wordIds") List<String> wordIds);

    int deleteWordTags(@Param("wordId") String wordId);

    int insertWordTag(@Param("wordId") String wordId, @Param("tagId") String tagId);

    List<VocabularyBookRow> selectBooks();

    String selectBookId(@Param("bookId") String bookId);

    String selectActiveBookId(@Param("userId") String userId);

    /** 已选择的词书（vocab_settings 有行即视为已选），按选择时间升序。 */
    List<String> selectSelectedBookIds(@Param("userId") String userId);

    /** 每本书 + 该学员的累计进度；ownerUserId 非空时把自建词书一并纳入可见范围。 */
    List<VocabularyBookStatRow> selectBookStats(
            @Param("userId") String userId,
            @Param("ownerUserId") String ownerUserId,
            @Param("now") Instant now,
            @Param("masteryStability") double masteryStability
    );

    /** 某本书今天已消耗的配额；kind = NEW 时数新学词，否则数复习词。 */
    int countBookDayProgress(
            @Param("userId") String userId,
            @Param("bookId") String bookId,
            @Param("kind") String kind,
            @Param("dayStart") Instant dayStart,
            @Param("dayEnd") Instant dayEnd
    );

    List<VocabularyStudyWordRow> selectDueReviewWordsInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("now") Instant now,
            @Param("limit") int limit,
            @Param("masteredOnly") boolean masteredOnly,
            @Param("masteryStability") double masteryStability
    );

    List<VocabularyStudyWordRow> selectNewStudyWordsInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("limit") int limit,
            @Param("scope") String scope
    );

    List<VocabularyStudyWordRow> selectMistakeWordsInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("now") Instant now,
            @Param("limit") int limit
    );

    int countNewStudyWordsInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("scope") String scope
    );

    int countDueReviewsInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("now") Instant now
    );

    int countMistakeWordsInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds
    );

    int countLearnedInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds
    );

    int countWordsInBooks(@Param("bookIds") List<String> bookIds);

    int countMasteredInBooks(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("masteryStability") double masteryStability
    );

    int countLearnedBetween(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    int deselectBooksExcept(
            @Param("userId") String userId,
            @Param("bookIds") List<String> bookIds
    );

    int activateBook(
            @Param("userId") String userId,
            @Param("bookId") String bookId,
            @Param("updatedAt") Instant updatedAt
    );

    int selectNextTagSortOrder();

    /** 按 id 取整本词书（用于自建书的归属校验）。 */
    VocabularyBookRow selectBookById(@Param("bookId") String bookId);

    // ---- 学员自建词书（T71）：写操作一律带 owner + built_in = 0 条件，0 行受影响即视为不存在。 ----

    int insertCustomBook(
            @Param("id") String id,
            @Param("slug") String slug,
            @Param("name") String name,
            @Param("description") String description,
            @Param("level") String level,
            @Param("examType") String examType,
            @Param("source") String source,
            @Param("sortOrder") int sortOrder,
            @Param("ownerUserId") String ownerUserId,
            @Param("now") Instant now
    );

    int countOwnedBooks(@Param("ownerUserId") String ownerUserId);

    int countOwnedBookName(
            @Param("ownerUserId") String ownerUserId,
            @Param("name") String name
    );

    int selectNextBookSortOrder();

    int updateCustomBook(
            @Param("bookId") String bookId,
            @Param("ownerUserId") String ownerUserId,
            @Param("name") String name,
            @Param("description") String description,
            @Param("level") String level,
            @Param("examType") String examType,
            @Param("now") Instant now
    );

    int deleteSettingsForBook(@Param("bookId") String bookId);

    int deleteCustomBook(
            @Param("bookId") String bookId,
            @Param("ownerUserId") String ownerUserId
    );

    int insertBookWord(
            @Param("bookId") String bookId,
            @Param("wordId") String wordId,
            @Param("seq") int seq,
            @Param("now") Instant now
    );

    int deleteBookWord(
            @Param("bookId") String bookId,
            @Param("wordId") String wordId
    );

    int countWordsInBook(@Param("bookId") String bookId);

    int selectMaxBookWordSeq(@Param("bookId") String bookId);

    List<String> selectExistingWordIds(@Param("wordIds") List<String> wordIds);

    List<VocabularyCustomBookWordRow> selectCustomBookWords(
            @Param("bookId") String bookId,
            @Param("keyword") String keyword,
            @Param("limit") int limit
    );
}
