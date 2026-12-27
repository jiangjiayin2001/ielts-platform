package com.ielts.platform.business.vocabulary.dto;

/**
 * 把收藏词归类后的返回体。{@code folderName} 为 null 表示该词现在处于未分类。
 */
public record VocabularyFavoriteFolderDataDto(
        String wordId,
        String folderId,
        String folderName
) {
}
