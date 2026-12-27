package com.ielts.platform.business.admin.practice.dto;

/**
 * One question as seen by an administrator in a paper part: includes {@code number} and the
 * stored JSON documents (answers included for checking).
 */
public record AdminPaperQuestionDto(
        String id,
        Integer number,
        int seq,
        String type,
        String content,
        String answer,
        String explanation
) {
}
