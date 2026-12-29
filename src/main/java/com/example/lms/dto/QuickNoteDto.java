package com.example.lms.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class QuickNoteDto {

    public record Request(
            @NotBlank(message = "Note text is required.")
            @Size(max = 10000, message = "A note must not exceed 10000 characters.")
            String text,
            Long sectionId) {
    }

    /** updatedAt = epoch milliseconds. */
    public record Response(String id, Long sectionId, String text, long updatedAt) {
    }
}