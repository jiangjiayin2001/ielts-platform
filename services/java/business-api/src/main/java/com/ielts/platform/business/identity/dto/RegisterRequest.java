package com.ielts.platform.business.identity.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Strict request body: unknown properties (including role) are rejected with 400. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record RegisterRequest(
        @NotBlank
        @Size(min = 3, max = 255)
        @Email
        String email,

        @NotBlank
        String password,

        @NotBlank
        @Size(min = 1, max = 50)
        String displayName,

        @Size(min = 1, max = 64)
        String timezone,

        @Pattern(regexp = "zh-CN|en-US", message = "Must be zh-CN or en-US.")
        String locale
) {
    public String timezoneOrDefault() {
        return timezone == null || timezone.isBlank() ? "Asia/Shanghai" : timezone;
    }

    public String localeOrDefault() {
        return locale == null || locale.isBlank() ? "zh-CN" : locale;
    }

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
