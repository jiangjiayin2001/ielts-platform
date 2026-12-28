package com.ielts.platform.business.admin.dto;

/** Frozen {@code PageMeta} schema. */
public record PageMetaDto(
        int page,
        int size,
        long totalElements,
        int totalPages
) {
}
