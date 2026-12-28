package com.ielts.platform.business.admin.account.dto;

/**
 * Contract {@code AdminAccountResetData}. {@code initialPassword} is returned exactly once in
 * this response; the platform never stores or returns the plaintext again.
 */
public record AdminAccountResetDataDto(
        AdminAccountItemDto account,
        String initialPassword
) {
}
