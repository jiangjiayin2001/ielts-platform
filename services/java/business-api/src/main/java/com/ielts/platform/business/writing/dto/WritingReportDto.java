package com.ielts.platform.business.writing.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.List;

/**
 * Structured report JSON stored in {@code writing_reviews.report_json} and returned by the status
 * endpoint once the review is COMPLETED. This is a rule-engine estimate, never an official IELTS
 * score; {@code confidenceOrLimitations} must always be present.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WritingReportDto(
        BigDecimal overallEstimate,
        String confidenceOrLimitations,
        int wordCount,
        int paragraphCount,
        List<WritingCriterionDto> criteria,
        List<String> strengths,
        List<WritingIssueDto> issues,
        List<String> actionableSuggestions,
        List<WritingLanguageExampleDto> languageExamples
) {

    public WritingReportDto {
        criteria = criteria == null ? List.of() : List.copyOf(criteria);
        strengths = strengths == null ? List.of() : List.copyOf(strengths);
        issues = issues == null ? List.of() : List.copyOf(issues);
        actionableSuggestions = actionableSuggestions == null
                ? List.of()
                : List.copyOf(actionableSuggestions);
        languageExamples = languageExamples == null ? List.of() : List.copyOf(languageExamples);
    }
}
