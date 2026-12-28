package com.ielts.platform.business.vocabulary.domain;

import java.util.Locale;

/** Fixed topic taxonomy of the vocabulary module (T57). */
public enum VocabularyTopic {
    EDUCATION("教育"),
    ENVIRONMENT("环境"),
    HEALTH("健康"),
    TECHNOLOGY("科技"),
    SOCIETY("社会"),
    WORK("工作"),
    TRAVEL("旅游"),
    MEDIA("媒体"),
    CULTURE("文化"),
    GOVERNMENT("政府"),
    ECONOMY("经济"),
    DAILY_LIFE("生活");

    public static final String UNCLASSIFIED_LABEL = "未分类";

    private final String label;

    VocabularyTopic(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    /** Returns the matching topic or {@code null} when the code is absent or unknown. */
    public static VocabularyTopic fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        try {
            return VocabularyTopic.valueOf(code.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** Chinese label for a stored topic code; legacy NULL rows fall into "未分类". */
    public static String labelOf(String code) {
        VocabularyTopic topic = fromCode(code);
        return topic == null ? UNCLASSIFIED_LABEL : topic.label();
    }
}
