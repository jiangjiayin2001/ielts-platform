package com.ielts.platform.business.writing.dto;

/** One issue found in the essay, with the original excerpt as evidence. */
public record WritingIssueDto(
        String criterion,
        String message,
        String evidence
) {
}
