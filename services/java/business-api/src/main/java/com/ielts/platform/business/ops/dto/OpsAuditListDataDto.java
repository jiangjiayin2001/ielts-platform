package com.ielts.platform.business.ops.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/ops/audit}: one page of audit rows plus result counts. */
public record OpsAuditListDataDto(
        List<OpsAuditItemDto> items,
        OpsPageMetaDto page,
        OpsAuditCountsDto counts
) {
}
