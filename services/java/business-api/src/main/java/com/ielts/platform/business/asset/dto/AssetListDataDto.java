package com.ielts.platform.business.asset.dto;

import com.ielts.platform.business.admin.dto.PageMetaDto;

import java.util.List;

/** Paginated asset list payload: newest first with offset pagination. */
public record AssetListDataDto(
        List<AssetItemDto> items,
        PageMetaDto page
) {
}
