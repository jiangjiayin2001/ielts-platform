package com.ielts.platform.business.ops.domain;

/** One aggregated ERROR endpoint with its latest status and message. */
public record OpsErrorPathRow(
        String method,
        String path,
        long count,
        Integer lastStatus,
        String lastMessage
) {
}
