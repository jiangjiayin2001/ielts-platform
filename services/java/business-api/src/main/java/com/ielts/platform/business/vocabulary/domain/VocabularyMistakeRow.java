package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One word in the learner's mistake book: {@code vocab_reviews} joined with {@code vocab_words}.
 *
 * <p>Only rows with {@code wrong_count > 0 AND correct_streak < 2} are returned — once a learner
 * has answered the word correctly twice in a row since the last miss it leaves the mistake book.
 */
public record VocabularyMistakeRow(
        UUID wordId,
        String word,
        String phoneticUk,
        String phoneticUs,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String topic,
        String cefr,
        String collocation,
        String illustrationUrl,
        String audioUkUrl,
        String audioUsUrl,
        String state,
        Double stability,
        Instant dueAt,
        int wrongCount,
        int correctStreak,
        Instant lastWrongAt,
        Instant lastReviewAt
) {
}