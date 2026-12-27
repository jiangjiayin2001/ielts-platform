package com.ielts.platform.business.practice.dto;

import java.util.List;

/** One saved draft answer of a paper session; exactly one of {@code value} / {@code values} is set. */
public record PaperDraftAnswerDto(
        String questionId,
        Integer number,
        String value,
        List<String> values
) {
}
