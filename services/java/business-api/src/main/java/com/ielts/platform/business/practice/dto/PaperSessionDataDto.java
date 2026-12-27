package com.ielts.platform.business.practice.dto;

import java.util.List;

/**
 * {@code data} payload of {@code POST /api/v1/papers/{paperId}/sessions} and
 * {@code GET /api/v1/paper-sessions/{sessionId}}.
 */
public record PaperSessionDataDto(
        String sessionId,
        String paperId,
        String paperTitle,
        String skill,
        String status,
        Integer timeLimitSeconds,
        String startedAt,
        List<PaperPartDto> parts,
        List<PaperDraftAnswerDto> answers
) {
}
