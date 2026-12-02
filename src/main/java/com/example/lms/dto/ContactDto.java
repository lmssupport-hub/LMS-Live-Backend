package com.example.lms.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class ContactDto {

    /** Setters trim, so validation sees the same value that gets stored. */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {
        @NotBlank(message = "Name is required.")
        @Size(max = 100, message = "Name must not exceed 100 characters.")
        private String name;

        @NotBlank(message = "Email is required.")
        @Email(regexp = "^[A-Za-z0-9_%+\\-]+(\\.[A-Za-z0-9_%+\\-]+)*@([A-Za-z0-9]([A-Za-z0-9\\-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,}$", message = "Enter a valid Email ID.")
        @Size(max = 254, message = "Enter a valid Email ID.")
        private String email;

        @NotBlank(message = "Message is required.")
        @Size(max = 2000, message = "Message must not exceed 2000 characters.")
        private String message;

        public void setName(String name) { this.name = trim(name); }
        public void setEmail(String email) { this.email = trim(email); }
        public void setMessage(String message) { this.message = trim(message); }

        private static String trim(String value) {
            return value == null ? null : value.trim();
        }
    }
}