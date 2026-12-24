package com.ielts.platform.business.practice.dto;

import java.util.List;

/**
 * A question as shown to the learner <em>before</em> grading: the correct answer and the
 * explanation are never part of this DTO.
 */
public record PracticeQuestionDto(
        String id,
        int seq,
        String type,
        String prompt,
        List<String> options
) {
}
