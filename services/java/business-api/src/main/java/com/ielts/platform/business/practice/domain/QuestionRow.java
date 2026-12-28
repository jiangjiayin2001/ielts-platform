package com.ielts.platform.business.practice.domain;

import java.util.UUID;

/**
 * One question row. The three JSON documents are kept as raw strings here on purpose: parsing and
 * canonical shaping belong to the service layer so the persistence layer stays free of content
 * semantics (ADR 0007: repository maps rows, service owns rules).
 */
public record QuestionRow(
        UUID id,
        int seq,
        QuestionType type,
        String contentJson,
        String answerJson,
        String explanationJson
) {
}
