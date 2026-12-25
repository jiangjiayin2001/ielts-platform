package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.writing.dto.WritingCriterionDto;
import com.ielts.platform.business.writing.dto.WritingIssueDto;
import com.ielts.platform.business.writing.dto.WritingLanguageExampleDto;
import com.ielts.platform.business.writing.dto.WritingReportDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Deterministic rule-engine scoring rules (T39). */
class RuleBasedWritingReviewerTest {

    private static final String TASK1_PROMPT =
            "The bar chart shows the percentage of commuters using four transport modes in 2010 and 2020.";

    private static final String TASK2_PROMPT =
            "Some people think that studying abroad brings more benefits than problems. Discuss both views.";

    private static final String TASK1_MISSING_DATA =
            "the chart shows information about transport in two cities. young people used buses and "
                    + "trains in the first year, and the numbers changed later. Walking was also common "
                    + "in the city centre. This essay describes the main patterns from the figure.";

    private static final String TASK1_WITH_DATA =
            "The bar chart compares the percentage of commuters using four transport modes in 2010 "
                    + "and 2020. Overall, bus usage decreased from 40 per cent to 25 per cent, whereas "
                    + "train usage increased approximately from 20 per cent to 35 per cent. Car use "
                    + "remained the highest category in both years, although it fell slightly. Walking "
                    + "was the lowest category, respectively, and dropped by a small amount. Compared "
                    + "with 2010, the overall pattern changed significantly, and the figures show a "
                    + "clear downward trend for private cars in the city centre.";

    private static final String TASK2_COMMON_ERRORS =
            "i think alot of peoples have trouble with writing. this is because they discuss about "
                    + "informations and get more better ideas. Most easiest way is to write every day.  "
                    + "Students can read advices from teachers. i believe practice helps.";

    private static final String TASK2_FULL =
            "Nowadays many students study English every day because they want to enter a good "
                    + "university and find a better job. In my view, daily practice is the most "
                    + "effective way to improve writing skills. For example, learners can keep a short "
                    + "diary and review it carefully every week. Although some people prefer speaking "
                    + "practice, writing practice is also extremely useful for examinations. In "
                    + "conclusion, regular writing helps students organise their ideas clearly and "
                    + "express their opinions with confidence.";

    private static final String TASK2_MISSING =
            "Technology has changed the way students learn in many schools today. Digital tools "
                    + "offer quick access to information and make homework easier to complete. "
                    + "Teachers can use videos and online exercises to support their lessons. Pupils "
                    + "often enjoy interactive activities more than traditional lectures. However, "
                    + "some parents worry that screens take too much time from reading and sport. "
                    + "Schools should teach children to use technology responsibly and balance screen "
                    + "time with outdoor activities. This is a complex topic for modern education.";

    private static final String FIFTEEN_WORD_SENTENCE =
            "Regular practice helps learners organise their ideas clearly and express opinions with "
                    + "evidence and examples. ";

    private static final String ESSAY_NEAR_FULL = FIFTEEN_WORD_SENTENCE.repeat(14);

    // FIXTURES

    private final RuleBasedWritingReviewer reviewer = new RuleBasedWritingReviewer();

    @Test
    void task1WithoutDataLanguageReportsMissingDataIssue() {
        WritingReportDto report =
                reviewer.review(WritingTaskType.TASK1, TASK1_PROMPT, TASK1_MISSING_DATA);

        assertThat(WritingTextAnalyzer.countTask1DataTerms(TASK1_MISSING_DATA)).isLessThan(5);
        assertThat(report.issues())
                .extracting(WritingIssueDto::message)
                .anyMatch(message -> message.contains("缺少数据描述用语"));
        assertThat(report.criteria()).hasSize(4);
        assertThat(report.confidenceOrLimitations()).contains("规则引擎预估");
    }

    @Test
    void task1WithEnoughDataLanguageHasNoMissingDataIssue() {
        WritingReportDto report =
                reviewer.review(WritingTaskType.TASK1, TASK1_PROMPT, TASK1_WITH_DATA);

        assertThat(WritingTextAnalyzer.countTask1DataTerms(TASK1_WITH_DATA)).isGreaterThanOrEqualTo(5);
        assertThat(report.issues())
                .extracting(WritingIssueDto::message)
                .noneMatch(message -> message.contains("缺少数据描述用语"));
    }

    @Test
    void task2MissingCategoriesBecomeIssues() {
        WritingReportDto report =
                reviewer.review(WritingTaskType.TASK2, TASK2_PROMPT, TASK2_MISSING);

        assertThat(report.issues())
                .extracting(WritingIssueDto::message)
                .anyMatch(message -> message.contains("立场表达"))
                .anyMatch(message -> message.contains("举例"))
                .anyMatch(message -> message.contains("让步"))
                .anyMatch(message -> message.contains("结论"));
    }

    @Test
    void commonErrorsAreListedAndExamplesComeFromTheEssay() {
        WritingReportDto report =
                reviewer.review(WritingTaskType.TASK2, TASK2_PROMPT, TASK2_COMMON_ERRORS);

        assertThat(report.issues())
                .extracting(WritingIssueDto::message)
                .anyMatch(message -> message.contains("alot"))
                .anyMatch(message -> message.contains("peoples"))
                .anyMatch(message -> message.contains("informations"))
                .anyMatch(message -> message.contains("advices"))
                .anyMatch(message -> message.contains("discuss about"))
                .anyMatch(message -> message.contains("more better"))
                .anyMatch(message -> message.contains("most easiest"))
                .anyMatch(message -> message.contains("连续空格"))
                .anyMatch(message -> message.contains("句号后"))
                .anyMatch(message -> message.contains("句首字母应大写"))
                .anyMatch(message -> message.contains("应大写为"));

        assertThat(report.languageExamples()).hasSizeGreaterThanOrEqualTo(2);
        for (WritingLanguageExampleDto example : report.languageExamples()) {
            assertThat(TASK2_COMMON_ERRORS).contains(example.original());
            assertThat(example.suggestion()).isNotBlank();
            assertThat(example.reason()).isNotBlank();
        }
    }

    @Test
    void shortEssayOverallIsCappedByWordCount() {
        WritingReportDto shortReport =
                reviewer.review(WritingTaskType.TASK2, TASK2_PROMPT, TASK2_COMMON_ERRORS);
        assertThat(shortReport.wordCount()).isLessThan(125);
        assertThat(shortReport.overallEstimate())
                .isBetween(new BigDecimal("3.0"), new BigDecimal("4.5"));

        WritingReportDto nearFull =
                reviewer.review(WritingTaskType.TASK2, TASK2_PROMPT, ESSAY_NEAR_FULL);
        assertThat(nearFull.wordCount()).isBetween(200, 249);
        assertThat(nearFull.overallEstimate())
                .isBetween(new BigDecimal("3.0"), new BigDecimal("5.0"));
    }

    @Test
    void estimateIsAlwaysWithinRangeAndHalfStep() {
        for (String essay : java.util.List.of(
                TASK1_MISSING_DATA, TASK1_WITH_DATA, TASK2_FULL, ESSAY_NEAR_FULL,
                TASK2_COMMON_ERRORS)) {
            WritingReportDto report =
                    reviewer.review(WritingTaskType.TASK2, TASK2_PROMPT, essay);
            assertThat(report.overallEstimate())
                    .isBetween(new BigDecimal("3.0"), new BigDecimal("8.0"));
            assertThat(report.overallEstimate().multiply(BigDecimal.valueOf(2))
                    .stripTrailingZeros().scale()).isLessThanOrEqualTo(0);
            for (WritingCriterionDto criterion : report.criteria()) {
                assertThat(criterion.estimate())
                        .isBetween(new BigDecimal("3.0"), new BigDecimal("8.0"));
                assertThat(criterion.estimate().multiply(BigDecimal.valueOf(2))
                        .stripTrailingZeros().scale()).isLessThanOrEqualTo(0);
            }
        }
    }

    @Test
    void sameInputProducesIdenticalReport() {
        WritingReportDto first =
                reviewer.review(WritingTaskType.TASK2, TASK2_PROMPT, TASK2_FULL);
        WritingReportDto second =
                reviewer.review(WritingTaskType.TASK2, TASK2_PROMPT, TASK2_FULL);

        assertThat(first).isEqualTo(second);
        assertThat(first.criteria())
                .extracting(WritingCriterionDto::criterion)
                .containsExactly(
                        "TASK_ACHIEVEMENT",
                        "COHERENCE_COHESION",
                        "LEXICAL_RESOURCE",
                        "GRAMMATICAL_RANGE_ACCURACY");
        assertThat(first.languageExamples()).hasSizeGreaterThanOrEqualTo(2);
    }
}
