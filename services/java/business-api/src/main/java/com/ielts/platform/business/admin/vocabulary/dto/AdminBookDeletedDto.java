package com.ielts.platform.business.admin.vocabulary.dto;

/** Data payload of {@code DELETE /api/v1/admin/vocabulary/books/{bookId}}. */
public record AdminBookDeletedDto(String bookId) {
}
