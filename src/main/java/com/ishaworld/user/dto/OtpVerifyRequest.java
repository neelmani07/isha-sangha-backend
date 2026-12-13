package com.ishaworld.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record OtpVerifyRequest(
        @Email @NotBlank String email,
        @NotBlank @Pattern(regexp = "\\d{6}", message = "must be a 6-digit code") String code,
        /** True when the member ticked "I agree to the Terms and Privacy Policy and I am 18 or older". */
        Boolean termsAccepted
) {
}
