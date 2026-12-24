package com.ielts.platform.business.identity.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@JsonIgnoreProperties(ignoreUnknown = false)
public record RefreshRequest(
        @NotBlank
        @Pattern(regexp = "^[A-Za-z0-9_-]{1,128}$", message = "Invalid refresh token format.")
        String refreshToken
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
