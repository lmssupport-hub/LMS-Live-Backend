package com.example.lms.dto;
 
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
 
import java.time.Instant;
import java.util.List;
import java.util.Set;
 
public final class SupportDto {
 
    private SupportDto() {
    }
 
    /** Learner list row: Ticket ID, Subject, Status. */
    public record Ticket(Long id, String subject, String status) {
    }
 
    public record Contact(boolean enabled, boolean available, String phone, String message) {
    }
 
    public record Reply(Long id, String message, boolean emailSent, Instant createdAt) {
    }
 
    /** What the Admin / Instructor sees. */
    public record TicketDetail(Long id, String subject, String description, String status,
                               String attachmentUrl, String learnerName, String learnerEmail,
                               Instant createdAt, List<Reply> replies) {
    }
 
    public record ReplyRequest(
            @NotBlank(message = "Please enter a reply.")
            @Size(max = 5000, message = "Reply cannot exceed 5,000 characters.")
            String message) {
    }
 
    public record Settings(
            @NotNull(message = "Please choose whether Support Contact is enabled.")
            Boolean contactEnabled,
            Set<Long> instructorIds) {
    }
}
 
 