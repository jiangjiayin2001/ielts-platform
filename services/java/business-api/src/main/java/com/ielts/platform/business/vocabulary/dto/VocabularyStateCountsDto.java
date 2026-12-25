package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Counts per FSRS state; NEW counts words the learner has not started yet. */
public record VocabularyStateCountsDto(
        @JsonProperty("NEW") int newCount,
        @JsonProperty("LEARNING") int learning,
        @JsonProperty("REVIEW") int review,
        @JsonProperty("RELEARNING") int relearning
) {
}
