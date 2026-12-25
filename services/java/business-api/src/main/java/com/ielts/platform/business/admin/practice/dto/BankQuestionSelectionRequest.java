package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Request body of {@code POST /api/v1/admin/papers/{paperId}/parts/{partId}/questions/from-bank}
 * (T58). {@code questionSetId} is optional: when omitted every question is fetched from its own
 * source question set.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record BankQuestionSelectionRequest(
        String questionSetId,
        List<String> questionIds
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
