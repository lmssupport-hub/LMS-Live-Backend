package com.example.lms.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Request / response bodies of /api/payments/online-banking/**. */
public final class OnlineBankingDto {

    private OnlineBankingDto() {
    }

    public record Bank(String code, String name, String shortName, boolean featured) {
    }

    public record Challenge(String challengeId, long expiresInSeconds, long resendAfterSeconds) {
    }

    /** No toString(): the password must never reach a log. */
    @lombok.Getter
    @lombok.Setter
    @NoArgsConstructor
    public static class LoginRequest {
        @NotNull(message = "Please select a package")
        @Positive(message = "Please select a package")
        private Long packageId;

        @NotBlank(message = "Please select your bank")
        @Size(max = 20, message = "Please select your bank")
        private String bankCode;

        @NotBlank(message = "Enter a valid User ID.")
        @Size(max = 50, message = "User ID must not exceed 50 characters.")
        private String userId;

        @NotBlank(message = "Enter your password.")
        @Size(max = 50, message = "Password must not exceed 50 characters.")
        private String password;
    }

    @Data
    @NoArgsConstructor
    public static class ResendRequest {
        @NotBlank(message = "Your bank session has expired. Please log in again.")
        @Size(max = 64, message = "Invalid bank session")
        private String challengeId;
    }

    @Data
    @NoArgsConstructor
    public static class VerifyRequest {
        @NotBlank(message = "Your bank session has expired. Please log in again.")
        @Size(max = 64, message = "Invalid bank session")
        private String challengeId;

        @NotBlank(message = "Enter a valid OTP.")
        @Pattern(regexp = "^[0-9]{6}$", message = "Enter a valid OTP.")
        private String otp;

        @NotNull(message = "Billing details are required")
        @Valid
        private PackageDto.BillingRequest billing;
    }
}