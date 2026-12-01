package com.vandank.wallet.api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Password limit is 72: BCrypt only uses the first 72 bytes, so anything longer would be
 * silently ignored. Better to reject it than to give users a false sense of security.
 */
public record SignupRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Size(min = 8, max = 72) String password) {
}
