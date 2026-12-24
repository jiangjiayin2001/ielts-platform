package com.ielts.platform.business.practice.dto;

import java.util.List;

/** One result question of a paper attempt; answers are a string, list of strings or null. */
public record PaperResultQuestionDto(
        Integer number,
        String type,
        Boolean correct,
        boolean gradable,
        Object yourAnswer,
        Object correctAnswer,
        String explanation
) {
}
