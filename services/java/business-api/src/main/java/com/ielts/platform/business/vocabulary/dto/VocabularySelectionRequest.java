package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * 词书选择请求体：一次提交「我要学哪几本书」。
 *
 * <p>语义是<b>幂等覆盖</b>：提交的集合就是最终选择集合，没在里面的书会被取消选择（但不会
 * 删除学习记录）。{@code activeBookId} 可选，用来指定统计口径的默认书；必须是集合里的书。
 */
public record VocabularySelectionRequest(
        List<String> bookIds,
        String activeBookId
) {
}
