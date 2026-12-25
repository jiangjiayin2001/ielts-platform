package com.ielts.platform.business.practice.dto;

/**
 * Summary of the learner's most recent SUBMITTED attempt for one paper skill. {@code band} is
 * derived from {@code EstimatedBandTable} (null for WRITING / SPEAKING or when there is no
 * gradable answer); {@code percent} uses gradable answers as the denominator.
 *
 * <p>{@code sessionId} identifies that exact attempt so the client can open its 解析 page directly
 * instead of asking the learner to supply a session id.
 */
public record PaperSkillLastResultDto(
        int correct,
        int total,
        Integer percent,
        Double band,
        String submittedAt,
        String sessionId
) {
}
