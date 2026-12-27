package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** One row of {@code vocab_reviews}: FSRS memory state of one word for one learner. */
public record VocabularyReviewRow(
        UUID id,
        UUID userId,
        UUID wordId,
        String state,
        double stability,
        double difficulty,
        int reps,
        int lapses,
        /**
         * 学员对这个词「答错过」的总次数：每次评 AGAIN 就加一，新词第一次答错也算。
         * FSRS 的 {@code lapses} 只统计「已记住的词又忘了」，新词第一次错不计入，
         * 所以复习队列的错词加权用这个字段，口径才对得上学员看到的「错过 N 次」。
         */
        int wrongCount,
        /**
         * 自最近一次答错以来连续答对的次数：答错清零，答对加一；错词本只保留
         * {@code wrong_count > 0 && correct_streak < 2} 的词，连续答对 2 次即移出错词本。
         */
        int correctStreak,
        /** 最近一次答错（rating = AGAIN）的时间，没答错过为 {@code null}。 */
        Instant lastWrongAt,
        Instant lastReviewAt,
        Instant dueAt,
        Instant createdAt,
        Instant updatedAt
) {
}
