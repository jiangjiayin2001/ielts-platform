package com.ielts.platform.business.admin.dto;

import java.util.List;

/** Frozen {@code StudentListData} schema (the {@code data} object of StudentListEnvelope). */
public record StudentListDataDto(
        List<StudentSummaryDto> items,
        PageMetaDto page
) {
}
