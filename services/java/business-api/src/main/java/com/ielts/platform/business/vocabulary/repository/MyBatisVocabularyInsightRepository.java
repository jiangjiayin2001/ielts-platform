package com.ielts.platform.business.vocabulary.repository;

import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerStatsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeBriefRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyPeriodTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWeakTagRow;
import com.ielts.platform.business.vocabulary.mapper.VocabularyInsightMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link VocabularyInsightRepository}; SQL lives in
 * {@code mappers/vocabulary/VocabularyInsightMapper.xml}.
 */
@Repository
public class MyBatisVocabularyInsightRepository implements VocabularyInsightRepository {

    private final VocabularyInsightMapper mapper;

    public MyBatisVocabularyInsightRepository(VocabularyInsightMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public List<VocabularyMistakeRow> findMistakeWords(UUID userId, int limit) {
        return mapper.selectMistakeWords(userId.toString(), limit);
    }

    @Override
    public int countMistakeWords(UUID userId) {
        return mapper.countMistakeWords(userId.toString());
    }

    @Override
    public int countClearedMistakeWords(UUID userId) {
        return mapper.countClearedMistakeWords(userId.toString());
    }

    @Override
    public List<VocabularyWeakTagRow> findTagAccuracy(UUID userId, Instant since) {
        return mapper.selectTagAccuracy(userId.toString(), since);
    }

    @Override
    public VocabularyAnswerStatsRow findAnswerStats(UUID userId, Instant start, Instant end) {
        VocabularyAnswerStatsRow row = mapper.selectAnswerStats(userId.toString(), start, end);
        return row == null ? new VocabularyAnswerStatsRow(0, 0) : row;
    }

    @Override
    public List<VocabularyAnswerLogRow> findAnswerLogs(UUID userId, Instant start, Instant end) {
        return mapper.selectAnswerLogs(userId.toString(), start, end);
    }

    @Override
    public List<Instant> findNewReviewTimes(UUID userId, Instant start, Instant end) {
        return mapper.selectNewReviewTimes(userId.toString(), start, end);
    }

    @Override
    public List<VocabularyMistakeBriefRow> findTopWrongWords(
            UUID userId, Instant start, Instant end, int limit) {
        return mapper.selectTopWrongWords(userId.toString(), start, end, limit);
    }

    @Override
    public List<VocabularyPeriodTagRow> findPeriodWeakTags(UUID userId, Instant start, Instant end) {
        return mapper.selectPeriodWeakTags(userId.toString(), start, end);
    }
}