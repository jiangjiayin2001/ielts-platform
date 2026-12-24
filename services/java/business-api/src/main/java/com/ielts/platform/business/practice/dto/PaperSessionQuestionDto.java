package com.ielts.platform.business.practice.dto;

import com.ielts.platform.business.practice.domain.QuestionContent;

/** One question of a paper session; answers and explanations are never included before submit. */
public record PaperSessionQuestionDto(
        String id,
        Integer number,
        int seq,
        String type,
        QuestionContent content
) {
}
