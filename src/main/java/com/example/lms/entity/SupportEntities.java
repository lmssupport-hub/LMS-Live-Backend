package com.example.lms.entity;
 
import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
 
/** All Technical Support entity classes in one file (static nested classes). */
public class SupportEntities {
 
    private SupportEntities() {
    }
 
    public static enum SupportTicketStatus {
        IN_PROGRESS,
        AWAITING_REPLY,
        RESOLVED
    }
 
    /** A learner's support ticket. Plain ids (no FK), like quick_notes. */
    @Entity(name = "SupportTicketEntity")
    @Table(
            name = "support_tickets",
            uniqueConstraints = @UniqueConstraint(name = "uk_support_ticket_learner_request",
                    columnNames = {"learner_id", "client_request_id"})
    )
    @Getter
    @Setter
    @NoArgsConstructor
    public static class SupportTicketEntity {
 
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
 
        @Column(name = "learner_id", nullable = false)
        private Long learnerId;
 
        @Column(name = "organization_id", nullable = false)
        private Long organizationId;
 
        @Column(name = "subject", nullable = false, length = 100)
        private String subject;
 
        @Column(name = "description", nullable = false, length = 1000)
        private String description;
 
        @Enumerated(EnumType.STRING)
        @Column(name = "status", nullable = false, length = 20)
        private SupportTicketStatus status = SupportTicketStatus.IN_PROGRESS;
 
        @Column(name = "attachment_url", length = 500)
        private String attachmentUrl;
 
        /** Sent by the browser; the same value twice means the same submission. */
        @Column(name = "client_request_id", nullable = false, length = 64)
        private String clientRequestId;
 
        @Column(name = "created_at", nullable = false)
        private Instant createdAt;
 
        @Column(name = "updated_at", nullable = false)
        private Instant updatedAt;
    }
 
    /** An Admin / Instructor reply to a ticket. */
    @Entity(name = "SupportTicketReplyEntity")
    @Table(name = "support_ticket_replies")
    @Getter
    @Setter
    @NoArgsConstructor
    public static class SupportTicketReplyEntity {
 
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;
 
        @Column(name = "ticket_id", nullable = false)
        private Long ticketId;
 
        @Column(name = "sender_id", nullable = false)
        private Long senderId;
 
        @Column(name = "message", nullable = false, length = 5000)
        private String message;
 
        /** false = the mail could not be handed to Resend, so it can be sent again. */
        @Column(name = "email_sent", nullable = false)
        private boolean emailSent;
 
        @Column(name = "created_at", nullable = false)
        private Instant createdAt;
    }
 
    /** One row per company. No row = Support Contact is off and only the Admin handles tickets. */
    @Entity(name = "SupportSettingsEntity")
    @Table(name = "support_settings")
    @Getter
    @Setter
    @NoArgsConstructor
    public static class SupportSettingsEntity {
 
        @Id
        @Column(name = "organization_id")
        private Long organizationId;
 
        @Column(name = "contact_enabled", nullable = false)
        private boolean contactEnabled;
 
        /** Instructors the Admin selected to handle tickets. */
        @ElementCollection(fetch = FetchType.EAGER)
        @CollectionTable(name = "support_handlers", joinColumns = @JoinColumn(name = "organization_id"))
        @Column(name = "user_id", nullable = false)
        private Set<Long> handlerIds = new HashSet<>();
    }
}
