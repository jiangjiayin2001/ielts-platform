package com.ielts.platform.business.practice.dto;

import java.util.List;

/** Questions of one part, grouped in part order. */
public record PaperResultPartDto(
        String partLabel,
        List<PaperResultQuestionDto> questions
) {
}
