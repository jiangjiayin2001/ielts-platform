package com.ielts.platform.business.practice.domain;

import java.util.List;
import java.util.UUID;

/**
 * One published question set as listed to a learner. {@code questionCount} is computed by the
 * query (never stored) so the list stays correct after content edits. {@code audioUrl} is the
 * optional relative address of a self-made listening audio file.
 *
 * <p>V20 drill metadata: {@code scene} and {@code difficulty} are optional labels; {@code published}
 * mirrors {@code question_sets.published}; {@code sortOrder} orders drills inside one paper;
 * {@code paperId} / {@code paperTitle} / {@code sourceLabel} / {@code paperTestLabel} /
 * {@code partLabel} describe the parent paper for paper-attached sets and are null for standalone
 * sets. {@code questionTypes} lists the distinct question types present in the set.
 */
public record QuestionSetRow(
        UUID id,
        String title,
        PracticeSkill skill,
        String level,
        String audioUrl,
        int questionCount,
        String scene,
        String difficulty,
        boolean published,
        int sortOrder,
        UUID paperId,
        String paperTitle,
        String sourceLabel,
        String paperTestLabel,
        String partLabel,
        List<QuestionType> questionTypes,
        String instructions,
        String passageText
) {

    public QuestionSetRow {
        questionTypes = questionTypes == null ? List.of() : List.copyOf(questionTypes);
    }

    /** Legacy constructor for callers/tests written before set-level material existed. */
    public QuestionSetRow(
            UUID id,
            String title,
            PracticeSkill skill,
            String level,
            String audioUrl,
            int questionCount,
            String scene,
            String difficulty,
            boolean published,
            int sortOrder,
            UUID paperId,
            String paperTitle,
            String sourceLabel,
            String paperTestLabel,
            String partLabel,
            List<QuestionType> questionTypes
    ) {
        this(id, title, skill, level, audioUrl, questionCount,
                scene, difficulty, published, sortOrder,
                paperId, paperTitle, sourceLabel, paperTestLabel, partLabel, questionTypes,
                null, null);
    }

    /** Legacy constructor for callers/tests written before V20 metadata existed. */
    public QuestionSetRow(
            UUID id,
            String title,
            PracticeSkill skill,
            String level,
            String audioUrl,
            int questionCount
    ) {
        this(id, title, skill, level, audioUrl, questionCount,
                null, null, true, 0, null, null, null, null, null, List.of(), null, null);
    }
}
