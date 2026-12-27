package com.ielts.platform.business.admin.account.dto;

import java.util.List;

/** Contract {@code AdminAccountListData}. */
public record AdminAccountListDataDto(
        List<AdminAccountItemDto> items,
        AdminAccountPageDto page,
        AdminAccountCountsDto counts
) {
}
