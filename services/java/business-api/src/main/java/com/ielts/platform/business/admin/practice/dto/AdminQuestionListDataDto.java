package com.ielts.platform.business.admin.practice.dto;

import java.util.List;

/**
 * Full question list of one library set ({@code GET /api/v1/admin/question-sets/{id}/questions}).
 *
 * <p>T84：后台编辑页从退役的 {@code /admin/practice/question-sets/{id}} 迁到题库统一接口后，
 * 需要一份「带结构化 content/answer」的题目列表；题组详情里的 {@code questions} 只有摘要
 * （number/type/promptExcerpt），不够回填表单。这里按 seq 升序返回完整题目。
 */
public record AdminQuestionListDataDto(List<AdminQuestionCreatedDto> items) {
}
