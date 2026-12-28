package com.ielts.platform.business.admin.practice.domain;

import com.ielts.platform.business.practice.domain.QuestionType;

/**
 * Read-only brief of one question inside a question-set detail response: the question number
 * ({@code seq}), its type and the first characters of the prompt excerpt extracted in SQL.
 */
public record AdminQuestionSetQuestionBriefRow(
        int number,
        QuestionType type,
        String promptExcerpt
) {
}
