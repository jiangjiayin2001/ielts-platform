package com.ielts.platform.business.admin.account.dto;

/** Contract {@code AdminAccountCounts}. */
public record AdminAccountCountsDto(
        int pending,
        int active,
        int disabled,
        int locked
) {
}
