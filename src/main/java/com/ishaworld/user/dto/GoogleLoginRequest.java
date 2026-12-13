package com.ishaworld.user.dto;

import jakarta.validation.constraints.NotBlank;

public record GoogleLoginRequest(
        @NotBlank String credential,
        /** True when the member ticked "I agree to the Terms and Privacy Policy and I am 18 or older". */
        Boolean termsAccepted
) {
}
