package com.ielts.platform.business.ops.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/ops/events}. */
public record OpsEventListDataDto(
        List<OpsEventDto> items,
        OpsPageMetaDto page,
        OpsEventCountsDto counts
) {
}
