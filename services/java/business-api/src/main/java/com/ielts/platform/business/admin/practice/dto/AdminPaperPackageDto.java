package com.ielts.platform.business.admin.practice.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Request body and export payload of the T58 paper package (formatVersion = 1). */
@JsonIgnoreProperties(ignoreUnknown = false)
public record AdminPaperPackageDto(
        Integer formatVersion,
        Paper paper,
        List<Part> parts
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Paper(
            String title,
            String module,
            String source,
            String sourceRef,
            String difficulty,
            String description
    ) {
        @JsonAnySetter
        public void rejectUnknown(String property, Object value) {
            throw new IllegalArgumentException("Unknown property.");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = false)
    public record Part(
            String skill,
            Integer partOrder,
            String partLabel,
            String title,
            String level,
            String instructions,
            String passageText,
            String audioUrl,
            Integer durationSeconds,
            List<AdminQuestionBody> questions
    ) {
        @JsonAnySetter
        public void rejectUnknown(String property, Object value) {
            throw new IllegalArgumentException("Unknown property.");
        }
    }
}
