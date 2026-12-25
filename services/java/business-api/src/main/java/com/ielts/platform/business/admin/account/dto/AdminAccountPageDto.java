package com.ielts.platform.business.admin.account.dto;

/** Contract {@code AdminAccountPage}. */
public record AdminAccountPageDto(
        int page,
        int pageSize,
        long total,
        int totalPages
) {
}
