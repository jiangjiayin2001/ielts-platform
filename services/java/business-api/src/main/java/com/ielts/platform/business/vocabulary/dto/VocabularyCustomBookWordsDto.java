package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * 自建词书的书内单词列表：{@code GET /api/v1/vocabulary/custom-books/{bookId}/words}。
 *
 * <p>只返回卡片要用的四个字段：拼写、词性、中文释义、id（移词时回传）。列表按加入顺序
 * （{@code vocab_book_words.seq}）稳定输出，最多 {@value #MAX_LIMIT} 条。
 */
public record VocabularyCustomBookWordsDto(List<Item> items, int total) {

    /** 单次返回上限：自建书是学员自己挑的，200 条足够一屏浏览 + 翻页前的判断。 */
    public static final int MAX_LIMIT = 200;

    public record Item(
            String wordId,
            String word,
            String partOfSpeech,
            String meaningCn
    ) {
    }
}
