package com.ielts.platform.business.admin.practice.dto;

import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;

/**
 * Response of creating / updating / adding one administrator question (T58). The three JSON
 * documents are returned as objects, matching {@link AdminQuestionBody}.
 */
public record AdminQuestionCreatedDto(
        String id,
        Integer number,
        int seq,
        String type,
        QuestionContent content,
        QuestionAnswer answer,
        QuestionExplanation explanation
) {
}
