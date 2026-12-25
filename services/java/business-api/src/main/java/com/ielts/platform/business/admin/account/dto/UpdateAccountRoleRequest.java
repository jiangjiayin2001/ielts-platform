package com.ielts.platform.business.admin.account.dto;

import jakarta.validation.constraints.NotBlank;

/** Role change request: only STUDENT or ADMIN are accepted. */
public record UpdateAccountRoleRequest(
        @NotBlank
        String role
) {
}
