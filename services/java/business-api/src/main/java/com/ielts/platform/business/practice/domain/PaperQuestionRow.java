package com.ielts.platform.business.practice.domain;

import java.util.UUID;

/**
 * One question inside a paper part: the legacy {@code seq} plus the paper-global {@code number}
 * (1..40), the owning part id and the raw JSON documents.
 */
public record PaperQuestionRow(
        UUID id,
        UUID questionSetId,
        Integer number,
        int seq,
        QuestionType type,
        String contentJson,
        String answerJson,
        String explanationJson
) {
}
