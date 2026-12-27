package com.ielts.platform.business.admin.practice.dto;

/** Response of {@code DELETE /api/v1/admin/papers/{paperId}/parts/{partId}} (T58). */
public record AdminPaperPartDeletedDto(
        String partId,
        boolean deleted
) {
}
