package com.ielts.platform.business.practice.dto;

import java.util.List;

/**
 * {@code data} payload of the session endpoints: the session header plus the questions the learner
 * may see. Answers and explanations only appear after submission, in {@link PracticeResultDataDto}.
 */
public record PracticeSessionDataDto(
        PracticeSessionDto session,
        List<PracticeQuestionDto> questions
) {
}
