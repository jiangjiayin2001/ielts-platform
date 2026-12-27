package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * 词书选择页的一本书：真实的词书内容 + 该学员在这本书上的进度与计划。
 *
 * <p>统计口径：{@code totalWords} 是书里的词数；{@code learned} 是学员在这本书上留下过
 * 复习记录的词数；{@code mastered} 是已进入长期记忆（FSRS stability ≥ 21 天）的词数；
 * {@code due} 是今天到期需要复习的词数。{@code progress} 是 learned / totalWords 的百分比，
 * 后端算好，避免前端各自四舍五入出现不一致。
 *
 * <p>{@code editable} 表示这本书是当前学员自建的（{@code owner_user_id} = 自己且非内置），
 * 前端据此显示「我的词书」标记与改名/删书/加词入口；平台词书一律为 false。
 */
public record VocabularyCatalogItemDto(
        String bookId,
        String name,
        String description,
        String level,
        String examType,
        boolean preset,
        int totalWords,
        int learned,
        int mastered,
        int due,
        int progress,
        boolean selected,
        boolean active,
        Integer newPerDay,
        Integer reviewPerDay,
        Double targetRetention,
        Boolean listenEnabled,
        Boolean spellingEnabled,
        String studyScope,
        boolean editable
) {
    public record Data(List<VocabularyCatalogItemDto> items, String activeBookId,
                       List<String> selectedBookIds, String state) {
    }
}
