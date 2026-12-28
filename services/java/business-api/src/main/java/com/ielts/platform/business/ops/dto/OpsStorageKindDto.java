package com.ielts.platform.business.ops.dto;

/** One asset kind bucket of {@link OpsStorageDto}: uploaded files and their total bytes. */
public record OpsStorageKindDto(
        String kind,
        long files,
        long bytes
) {
}
