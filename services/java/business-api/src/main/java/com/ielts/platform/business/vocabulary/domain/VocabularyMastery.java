package com.ielts.platform.business.vocabulary.domain;

/**
 * 「已掌握」的唯一判定口径。
 *
 * <p>之前这个 21 天阈值散落在 {@code VocabularyStudyService}、{@code VocabularyInsightService}
 * 和 SQL 字面量里三处，改一处就会前后不一致。现在只在这里定义，SQL 也改为传入参数。
 */
public final class VocabularyMastery {

    /** 进入长期记忆的 FSRS stability 门槛（天）。 */
    public static final double STABILITY_DAYS = 21.0;

    private VocabularyMastery() {
    }

    /** 一次复习状态算不算「已掌握」。 */
    public static boolean isMastered(String state, Double stability) {
        return "REVIEW".equals(state) && stability != null && stability >= STABILITY_DAYS;
    }
}
