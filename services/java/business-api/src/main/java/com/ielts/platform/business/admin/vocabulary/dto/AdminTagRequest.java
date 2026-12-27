package com.ielts.platform.business.admin.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Request body of {@code POST /api/v1/admin/vocabulary/tags} and its rename endpoint. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record AdminTagRequest(String name) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
