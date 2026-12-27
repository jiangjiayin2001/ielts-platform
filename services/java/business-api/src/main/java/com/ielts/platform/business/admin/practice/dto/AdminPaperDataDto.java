package com.ielts.platform.business.admin.practice.dto;

/** {@code data} payload of {@code POST /api/v1/admin/papers} and {@code PATCH .../{id}}. */
public record AdminPaperDataDto(AdminPaperDetailDto paper) {
}
