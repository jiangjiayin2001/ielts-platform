package com.ielts.platform.business.writing.dto;

import java.util.List;

/** List response of {@code GET /api/v1/writing/reviews}; there is deliberately no offset paging. */
public record WritingReviewListDataDto(List<WritingReviewListItemDto> items) {

    public WritingReviewListDataDto {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
