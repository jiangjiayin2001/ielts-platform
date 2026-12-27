package com.ielts.platform.business.ops.dto;

/** One ERROR endpoint group with its latest status and message. */
public record OpsErrorPathDto(
        String method,
        String path,
        long count,
        Integer lastStatus,
        String lastMessage
) {
}
