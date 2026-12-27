package com.ielts.platform.business.practice.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * {@code questions.content_json} document (V12 + V14 + V15).
 *
 * <p>{@code options} is empty for free-text question types. {@code minWords} is only meaningful for
 * {@code ESSAY}, {@code part} and {@code bulletPoints} only for {@code SPEAKING_PROMPT}. The T30
 * fields are optional for legacy questions and carry paper/group metadata: global {@code number}
 * (1..40), {@code groupKey}/{@code groupTitle}/{@code groupInstructions}, shared markdown
 * {@code sharedText}, {@code imageUrl}, matching {@code pool}, and completion {@code blankCount}
 * (defaults to 1). Unknown properties are ignored so content can gain fields without breaking old
 * API nodes.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record QuestionContent(
        String prompt,
        List<String> options,
        Integer minWords,
        String part,
        List<String> bulletPoints,
        Integer number,
        String groupKey,
        String groupTitle,
        String groupInstructions,
        String sharedText,
        String imageUrl,
        List<String> pool,
        Integer blankCount
) {

    public QuestionContent {
        options = options == null ? List.of() : List.copyOf(options);
        bulletPoints = bulletPoints == null ? List.of() : List.copyOf(bulletPoints);
        pool = pool == null ? List.of() : List.copyOf(pool);
    }

    /** Legacy constructor without the T30 paper/group fields. */
    public QuestionContent(
            String prompt,
            List<String> options,
            Integer minWords,
            String part,
            List<String> bulletPoints
    ) {
        this(prompt, options, minWords, part, bulletPoints,
                null, null, null, null, null, null, null, null);
    }
}
