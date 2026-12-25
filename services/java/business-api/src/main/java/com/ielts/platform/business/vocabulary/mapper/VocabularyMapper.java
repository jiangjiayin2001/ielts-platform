package com.ielts.platform.business.vocabulary.mapper;

import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteItemRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyFavoriteRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyNotebookRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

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
            @Param("limit") int limit
    );

    int countNotebook(@Param("userId") String userId);
}
