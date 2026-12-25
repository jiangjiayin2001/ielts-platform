package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Per-type shape rules of the T58 administrator question object (QuestionShapeValidator). */
class QuestionShapeValidatorTest {

    private final QuestionShapeValidator validator = new QuestionShapeValidator(new ObjectMapper());

    @Test
    @DisplayName("SINGLE_CHOICE rejects fewer than two options and answer keys outside the options")
    void singleChoiceRules() {
        QuestionContent oneOption = content("Pick one", List.of("Only"), null, null, List.of(), List.of(), null);
        assertThatThrownBy(() -> validator.validate(
                QuestionType.SINGLE_CHOICE, oneOption, new QuestionAnswer("A"), null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(ex, "content.options", "单选题至少需要 2 个选项"));

        QuestionContent twoOptions = content("Pick one", List.of("Alpha", "Beta"), null, null, List.of(), List.of(), null);
        assertThatThrownBy(() -> validator.validate(
                QuestionType.SINGLE_CHOICE, twoOptions, new QuestionAnswer("C"), null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(ex, "answer.value", "单选题答案必须是选项键（A/B/C…）"));
    }

    @Test
    @DisplayName("MULTIPLE_ANSWER accepts one selected option, uppercases keys and rejects duplicates")
    void multipleAnswerRules() {
        QuestionContent threeOptions = content("Pick", List.of("Alpha", "Beta", "Gamma"), null, null, List.of(), List.of(), null);

        QuestionShapeValidator.ValidatedQuestion valid = validator.validate(
                QuestionType.MULTIPLE_ANSWER,
                threeOptions,
                new QuestionAnswer(null, List.of("a")),
                null);
        assertThat(valid.answer().values()).containsExactly("A");

        assertThatThrownBy(() -> validator.validate(
                QuestionType.MULTIPLE_ANSWER,
                threeOptions,
                new QuestionAnswer(null, List.of("A", "a")),
                null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(ex, "answer.values", "多选题答案不能重复"));
    }

    @Test
    @DisplayName("COMPLETION rejects answer.values whose size differs from blankCount with a Chinese message")
    void completionRequiresMatchingAnswerCount() {
        QuestionContent twoBlanks = content(
                "One: ____ Two: ____", List.of(), null, null, List.of(), List.of(), 2);

        assertThatThrownBy(() -> validator.validate(
                QuestionType.COMPLETION,
                twoBlanks,
                new QuestionAnswer(null, List.of("only-one")),
                new QuestionExplanation("reason")))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    assertValidation(ex, "answer.values", "填空题答案数量必须等于空格数");
                    assertThat(((AuthException) ex).details().get(0).reason()).contains("空格");
                });
    }

    @Test
    @DisplayName("TRUE_FALSE_NOT_GIVEN normalizes T/F/NG and spaced NOT GIVEN verdicts")
    void trueFalseNormalizesVerdicts() {
        QuestionContent statement = content("The statement is true.", List.of(), null, null, List.of(), List.of(), null);

        assertThat(normalizedVerdict(QuestionType.TRUE_FALSE_NOT_GIVEN, statement, "t")).isEqualTo("TRUE");
        assertThat(normalizedVerdict(QuestionType.TRUE_FALSE_NOT_GIVEN, statement, "F")).isEqualTo("FALSE");
        assertThat(normalizedVerdict(QuestionType.TRUE_FALSE_NOT_GIVEN, statement, "NOT GIVEN"))
                .isEqualTo("NOT GIVEN");
        assertThat(normalizedVerdict(QuestionType.TRUE_FALSE_NOT_GIVEN, statement, "ng"))
                .isEqualTo("NOT GIVEN");

        assertThatThrownBy(() -> validator.validate(
                QuestionType.TRUE_FALSE_NOT_GIVEN,
                statement,
                new QuestionAnswer("maybe"),
                null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(
                        ex, "answer.value", "判断题答案必须是 TRUE、FALSE 或 NOT GIVEN"));
    }

    @Test
    @DisplayName("YES_NO_NOT_GIVEN normalizes Y/N/NG shorthand and rejects other verdicts")
    void yesNoNormalizesVerdicts() {
        QuestionContent statement = content("Do you agree?", List.of(), null, null, List.of(), List.of(), null);

        assertThat(normalizedVerdict(QuestionType.YES_NO_NOT_GIVEN, statement, "y")).isEqualTo("YES");
        assertThat(normalizedVerdict(QuestionType.YES_NO_NOT_GIVEN, statement, "n")).isEqualTo("NO");
        assertThat(normalizedVerdict(QuestionType.YES_NO_NOT_GIVEN, statement, "ng")).isEqualTo("NOT GIVEN");

        assertThatThrownBy(() -> validator.validate(
                QuestionType.YES_NO_NOT_GIVEN,
                statement,
                new QuestionAnswer("TRUE"),
                null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(
                        ex, "answer.value", "是非题答案必须是 YES、NO 或 NOT GIVEN"));
    }

    @Test
    @DisplayName("MATCHING requires a pool of at least two entries and an answer inside the pool keys")
    void matchingRules() {
        QuestionContent pool = content(
                "Match the person", List.of(), null, null, List.of(),
                List.of("A. Mia", "B. Daniel"), null);

        QuestionShapeValidator.ValidatedQuestion valid = validator.validate(
                QuestionType.MATCHING, pool, new QuestionAnswer("B"), null);
        assertThat(valid.answer().value()).isEqualTo("B");

        QuestionContent tinyPool = content(
                "Match", List.of(), null, null, List.of(), List.of("A. Mia"), null);
        assertThatThrownBy(() -> validator.validate(
                QuestionType.MATCHING, tinyPool, new QuestionAnswer("A"), null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(ex, "content.pool", "匹配题选项池至少需要 2 项"));

        assertThatThrownBy(() -> validator.validate(
                QuestionType.MATCHING, pool, new QuestionAnswer("Z"), null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(ex, "answer.value", "匹配题答案必须是选项池中的键"));
    }

    @Test
    @DisplayName("SHORT_ANSWER rejects answers longer than five words with the exact Chinese message")
    void shortAnswerRejectsMoreThanFiveWords() {
        QuestionContent brief = content("Short answer", List.of(), null, null, List.of(), List.of(), null);

        assertThatThrownBy(() -> validator.validate(
                QuestionType.SHORT_ANSWER,
                brief,
                new QuestionAnswer("one two three four five six"),
                null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(
                        ex, "answer.value", "简答题答案不能超过 5 个词"));

        QuestionShapeValidator.ValidatedQuestion valid = validator.validate(
                QuestionType.SHORT_ANSWER,
                brief,
                new QuestionAnswer("one two three four five"),
                null);
        assertThat(valid.answer().value()).isEqualTo("one two three four five");
    }

    @Test
    @DisplayName("ESSAY and SPEAKING_PROMPT allow empty answers and reject non-empty options")
    void essayAndSpeakingRules() {
        QuestionContent essay = content(
                "Write about a city you know.", List.of(), 250, null, List.of(), List.of(), null);
        QuestionShapeValidator.ValidatedQuestion validatedEssay = validator.validate(
                QuestionType.ESSAY, essay, new QuestionAnswer(null, List.of()), null);
        assertThat(validatedEssay.answer().isEmpty()).isTrue();

        QuestionContent essayWithOptions = content(
                "Write about a city.", List.of("Option A"), 250, null, List.of(), List.of(), null);
        assertThatThrownBy(() -> validator.validate(
                QuestionType.ESSAY, essayWithOptions, new QuestionAnswer(null, List.of()), null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(ex, "content.options", "作文题不能设置选项"));

        QuestionContent speaking = content(
                "Talk about a book you read.", List.of(), null, "PART2", List.of("Title", "Reason"),
                List.of(), null);
        QuestionShapeValidator.ValidatedQuestion validatedSpeaking = validator.validate(
                QuestionType.SPEAKING_PROMPT, speaking, new QuestionAnswer(null, List.of()), null);
        assertThat(validatedSpeaking.type()).isEqualTo(QuestionType.SPEAKING_PROMPT);

        QuestionContent badSpeaking = content(
                "Talk about a book.", List.of(), null, "PART4", List.of(), List.of(), null);
        assertThatThrownBy(() -> validator.validate(
                QuestionType.SPEAKING_PROMPT, badSpeaking, new QuestionAnswer(null, List.of()), null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(
                        ex, "content.part", "口语部分只能是 PART1、PART2 或 PART3"));
    }

    @Test
    @DisplayName("collectErrors returns path-qualified Chinese messages for import previews")
    void collectErrorsFormatsPath() {
        QuestionContent twoBlanks = content(
                "One: ____ Two: ____", List.of(), null, null, List.of(), List.of(), 2);

        List<String> errors = validator.collectErrors(
                QuestionType.COMPLETION,
                twoBlanks,
                new QuestionAnswer(null, List.of("only-one")),
                null,
                "parts[1].questions[3]");

        assertThat(errors).containsExactly(
                "parts[1].questions[3].answer: 填空题答案数量必须等于空格数");
    }

    @Test
    @DisplayName("blank prompts are rejected with a Chinese prompt message")
    void rejectsBlankPrompt() {
        QuestionContent blank = content("  ", List.of(), null, null, List.of(), List.of(), null);

        assertThatThrownBy(() -> validator.validate(
                QuestionType.SHORT_ANSWER, blank, new QuestionAnswer("ok"), null))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertValidation(ex, "content.prompt", "题干不能为空"));
    }

    private String normalizedVerdict(QuestionType type, QuestionContent content, String rawAnswer) {
        return validator.validate(type, content, new QuestionAnswer(rawAnswer), null).answer().value();
    }

    private static QuestionContent content(
            String prompt,
            List<String> options,
            Integer minWords,
            String part,
            List<String> bulletPoints,
            List<String> pool,
            Integer blankCount
    ) {
        return new QuestionContent(
                prompt,
                options,
                minWords,
                part,
                bulletPoints,
                null,
                null,
                null,
                null,
                null,
                null,
                pool,
                blankCount);
    }

    private static void assertValidation(Throwable throwable, String field, String reason) {
        AuthException ex = (AuthException) throwable;
        assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ex.details()).singleElement().satisfies(detail -> {
            assertThat(detail.field()).isEqualTo(field);
            assertThat(detail.reason()).isEqualTo(reason);
        });
    }
}
