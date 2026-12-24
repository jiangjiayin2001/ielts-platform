package com.ielts.platform.business.vocabulary.repository;

import com.ielts.platform.business.vocabulary.domain.VocabularyProgressRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyTodayRow;
import com.ielts.platform.business.vocabulary.domain.VocabularyWordRow;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
}
