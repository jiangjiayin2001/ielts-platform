package com.ielts.platform.business.admin.account.dto;

import jakarta.validation.constraints.NotBlank;

/** Status change request: only ACTIVE or DISABLED are accepted. */
public record UpdateAccountStatusRequest(
        @NotBlank
        String status
) {
}
