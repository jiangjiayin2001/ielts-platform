package com.ielts.platform.business.ops.dto;

/** Page metadata of the operations event list (1-based page, pageSize named explicitly). */
public record OpsPageMetaDto(
        int page,
        int pageSize,
        long total,
        int totalPages
) {
}
