package com.ielts.platform.business.practice.dto;

import java.util.List;

/** {@code data} payload of {@code GET /api/v1/papers}. */
public record PaperListDataDto(List<PaperSummaryDto> items) {
}
