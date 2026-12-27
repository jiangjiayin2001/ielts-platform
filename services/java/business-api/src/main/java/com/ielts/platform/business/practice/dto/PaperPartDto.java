package com.ielts.platform.business.practice.dto;

import java.util.List;

/** One part of a paper session (a listening part, a reading passage or a writing task). */
public record PaperPartDto(
        String id,
        String partLabel,
        Integer partOrder,
        String title,
        String instructions,
        String passageText,
        String audioUrl,
        List<PaperSessionQuestionDto> questions
) {
}
