package com.example.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * The certificate setup of ONE course (Organize page -> Add Activity -> Certificate).
 * One row per course: UNIQUE(course_id). A course without a row uses the organization's design and validity
 * (certificate_templates).
 *
 * The design is stored as one JSON text (the same shape as the organization design) so the course design can never
 * drift from it field by field. The validity lives in real columns because the issuing code reads it on its own.
 * Plain ids (no FK), like the other certificate tables.
 */
@Entity
@Table(
        name = "course_certificates",
        uniqueConstraints = @UniqueConstraint(name = "uq_course_certificate_course", columnNames = "course_id"),
        indexes = @Index(name = "idx_course_certificate_org", columnList = "organization_id")
)
@Getter
@Setter
@NoArgsConstructor
public class CourseCertificateEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    /** Company admin id that owns the course (PackageService.resolveOwnerId). */
    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    /** Normalised design as JSON (CertificateTemplateDto.Response without validity / updatedAt). */
    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "design_json", nullable = false, columnDefinition = "TEXT")
    private String designJson;

    /** How long a certificate of THIS course stays valid after it is issued. Both null = never expires. */
    @Column(name = "validity_value")
    private Integer validityValue;

    /** DAYS | MONTHS | YEARS */
    @Column(name = "validity_unit", length = 10)
    private String validityUnit;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** User id of the admin who saved it last. */
    @Column(name = "updated_by")
    private Long updatedBy;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}