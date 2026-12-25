package com.ielts.platform.business.admin.account.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Create-account request. Email and display name reuse the exact annotations of
 * {@code RegisterRequest}; unknown properties are rejected with 400. {@code role} is kept as a
 * string here so the service can map OPS (and any other value) to ACCOUNT_ROLE_NOT_ALLOWED.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateAccountRequest(
        @NotBlank
        @Size(min = 3, max = 255)
        @Email
        String email,

        @NotBlank
        @Size(min = 1, max = 50)
        String displayName,

        @NotBlank
        String role
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
