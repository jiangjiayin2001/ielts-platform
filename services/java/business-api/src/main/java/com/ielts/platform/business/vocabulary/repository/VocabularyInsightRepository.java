package com.ielts.platform.business.vocabulary.repository;

import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerLogRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyAnswerStatsRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeBriefRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyMistakeRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyPeriodTagRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWeakTagRow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence port of the vocabulary insight slice (P2 错词本 + 薄弱词诊断, P3 学习周报月报).
 * Every method takes the learner id explicitly so ownership never comes from request input.
 */
public interface VocabularyInsightRepository {

    /** Active mistake-book words ({@code wrong_count > 0 && correct_streak < 2}), most missed first. */
    List<VocabularyMistakeRow> findMistakeWords(UUID userId, int limit);

    int countMistakeWords(UUID userId);

    /** Words that were missed before but have been answered correctly twice in a row since. */
    int countClearedMistakeWords(UUID userId);

    /** Per-tag aggregates; attempt counters only include answers at or after {@code since}. */
    List<VocabularyWeakTagRow> findTagAccuracy(UUID userId, Instant since);

    VocabularyAnswerStatsRow findAnswerStats(UUID userId, Instant start, Instant end);

    List<VocabularyAnswerLogRow> findAnswerLogs(UUID userId, Instant start, Instant end);

    /** First-learned instants of words newly studied inside the window. */
    List<Instant> findNewReviewTimes(UUID userId, Instant start, Instant end);

    List<VocabularyMistakeBriefRow> findTopWrongWords(UUID userId, Instant start, Instant end, int limit);

    List<VocabularyPeriodTagRow> findPeriodWeakTags(UUID userId, Instant start, Instant end);
}