package com.ielts.platform.business.admin.account.dto;

/**
 * Contract {@code AdminAccountCreatedData}. {@code initialPassword} is returned exactly once in
 * this response; the platform never stores or returns the plaintext again.
 */
public record AdminAccountCreatedDataDto(
        AdminAccountItemDto account,
        String initialPassword
) {
}
