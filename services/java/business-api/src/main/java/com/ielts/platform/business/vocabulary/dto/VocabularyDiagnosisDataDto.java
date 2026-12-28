package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** Weak-word diagnosis payload ({@code GET /api/v1/vocabulary/notebook/diagnosis}). */
public record VocabularyDiagnosisDataDto(
        int totalLearned,
        int activeMistakes,
        int clearedMistakes,
        int attempts,
        int correctAnswers,
        Integer accuracyPercent,
        List<VocabularyWeakTagDto> weakTags,
        List<VocabularyMistakeBriefDto> weakWords
) {
}