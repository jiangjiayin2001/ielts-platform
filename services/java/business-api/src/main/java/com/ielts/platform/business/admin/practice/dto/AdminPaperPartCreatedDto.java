package com.ielts.platform.business.admin.practice.dto;

/** {@code data} payload of {@code POST /api/v1/admin/papers/{id}/parts}. */
public record AdminPaperPartCreatedDto(
        String partId,
        int questionCount
) {
}
