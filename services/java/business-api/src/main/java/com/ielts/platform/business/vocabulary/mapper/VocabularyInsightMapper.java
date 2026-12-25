package com.ielts.platform.business.vocabulary.mapper;

import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerStatsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeBriefRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyPeriodTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWeakTagRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.List;

/**
 * Native MyBatis mapper for the vocabulary insight slice (P2 错词本 / 薄弱词诊断, P3 周报月报).
 * SQL lives in {@code classpath:mappers/vocabulary/VocabularyInsightMapper.xml}.
 */
@Mapper
public interface VocabularyInsightMapper {

    List<VocabularyMistakeRow> selectMistakeWords(
            @Param("userId") String userId,
            @Param("limit") int limit
    );

    int countMistakeWords(@Param("userId") String userId);

    int countClearedMistakeWords(@Param("userId") String userId);

    List<VocabularyWeakTagRow> selectTagAccuracy(
            @Param("userId") String userId,
            @Param("since") Instant since
    );

    VocabularyAnswerStatsRow selectAnswerStats(
            @Param("userId") String userId,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    List<VocabularyAnswerLogRow> selectAnswerLogs(
            @Param("userId") String userId,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    List<Instant> selectNewReviewTimes(
            @Param("userId") String userId,
            @Param("start") Instant start,
            @Param("end") Instant end
    );

    List<VocabularyMistakeBriefRow> selectTopWrongWords(
            @Param("userId") String userId,
            @Param("start") Instant start,
            @Param("end") Instant end,
            @Param("limit") int limit
    );

    List<VocabularyPeriodTagRow> selectPeriodWeakTags(
            @Param("userId") String userId,
            @Param("start") Instant start,
            @Param("end") Instant end
    );
}