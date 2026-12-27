package com.ielts.platform.business.practice.domain;

import java.util.Map;

/**
 * Single source of truth for the Chinese display names of every {@link QuestionType}.
 *
 * <p>The labels are used by the learner drill facets endpoint and are the naming convention the
 * front end mirrors; keep edits here only (do not duplicate the map in controllers/services).
 */
public final class QuestionTypeLabels {

    private static final Map<QuestionType, String> LABELS = Map.of(
            QuestionType.SINGLE_CHOICE, "单选题",
            QuestionType.MULTIPLE_ANSWER, "多选题",
            QuestionType.TRUE_FALSE_NOT_GIVEN, "判断题（T/F/NG）",
            QuestionType.YES_NO_NOT_GIVEN, "观点判断（Y/N/NG）",
            QuestionType.MATCHING, "匹配题",
            QuestionType.COMPLETION, "填空题",
            QuestionType.SHORT_ANSWER, "简答题",
            QuestionType.ESSAY, "写作",
            QuestionType.SPEAKING_PROMPT, "口语");

    private QuestionTypeLabels() {
    }

    public static String labelOf(QuestionType type) {
        return type == null ? null : LABELS.getOrDefault(type, type.name());
    }
}
