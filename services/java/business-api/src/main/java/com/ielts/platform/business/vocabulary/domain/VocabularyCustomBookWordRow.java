package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** 自建词书里的一条词：只取卡片要显示的字段，避免把整行 vocab_words 搬出来。 */
public record VocabularyCustomBookWordRow(
        UUID wordId,
        String word,
        String partOfSpeech,
        String meaningCn
) {
}
