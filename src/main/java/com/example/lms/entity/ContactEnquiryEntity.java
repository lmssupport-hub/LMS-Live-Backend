package com.example.lms.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** One submission of the public "Contact Us" form. */
@Entity
@Table(name = "contact_enquiries")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContactEnquiryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "message", nullable = false, length = 2000)
    private String message;

    /** True once the notification mail reached at least one Super Admin. */
    @Column(name = "notified", nullable = false)
    @Builder.Default
    private boolean notified = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}