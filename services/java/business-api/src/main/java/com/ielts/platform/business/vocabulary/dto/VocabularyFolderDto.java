package com.ielts.platform.business.vocabulary.dto;

/** 生词本分类，{@code wordCount} 是该分类下已收藏的词数。 */
public record VocabularyFolderDto(
        String id,
        String name,
        int wordCount
) {
}