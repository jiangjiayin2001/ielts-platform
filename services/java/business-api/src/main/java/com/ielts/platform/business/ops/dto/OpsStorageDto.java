package com.ielts.platform.business.ops.dto;

import java.util.List;

/**
 * Upload storage section of {@code GET /api/v1/ops/system}: the configured root, the files and
 * bytes actually on disk (walk capped, see {@code truncated}) and the file-system free/total
 * space of that volume. {@code kinds} comes from the {@code assets} table and may be empty when
 * nothing has been uploaded yet.
 */
public record OpsStorageDto(
        String root,
        long files,
        long bytes,
        boolean truncated,
        Long diskTotalBytes,
        Long diskFreeBytes,
        List<OpsStorageKindDto> kinds
) {
}
