package com.ielts.platform.business.practice.dto;

import java.util.List;

/** {@code data} payload of submit and of a re-read submitted session. */
public record PracticeResultDataDto(
        PracticeResultDto result,
        List<PracticeResultItemDto> items
) {
}
