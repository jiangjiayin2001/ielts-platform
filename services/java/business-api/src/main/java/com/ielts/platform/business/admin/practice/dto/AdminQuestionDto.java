package com.ielts.platform.business.admin.practice.dto;

/**
 * One question as seen by an administrator: unlike the learner DTO, the JSON answer and
 * explanation are intentionally included.
 */
public record AdminQuestionDto(
        String id,
        int seq,
        String type,
        String content,
        String answer,
        String explanation
) {
}
