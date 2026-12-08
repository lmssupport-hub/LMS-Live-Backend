package com.example.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** A certificate that was replaced by a renewal, kept as the record of what the learner held before. */
@Entity
@Table(
        name = "certificate_history",
        // also stops the same certificate being replaced twice by two requests at the same moment
        uniqueConstraints = @UniqueConstraint(name = "uq_certificate_history_number", columnNames = "certificate_number")
)
@Getter
@Setter
@NoArgsConstructor
public class CertificateHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "certificate_number", nullable = false, length = 40)
    private String certificateNumber;

    @Column(name = "issued_at", nullable = false)
    private LocalDateTime issuedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;
}