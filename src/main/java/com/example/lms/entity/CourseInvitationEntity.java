package com.example.lms.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * One row = the admin invited one learner to one course (Enroll Course popup).
 *
 * An invitation is NOT an enrollment: the learner gets no access until he enrols (and pays, for a paid
 * course) from his own course list. Until then the Enrolled Course List shows him as "Not Enrolled".
 * The row also keeps him out of the Enroll User dropdown, so he is not mailed twice by accident.
 */
@Entity
@Table(
        name = "course_invitations",
        uniqueConstraints = @UniqueConstraint(name = "uk_invitation_course_user", columnNames = {"course_id", "user_id"}),
        indexes = @Index(name = "idx_invitation_user", columnList = "user_id")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseInvitationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "invited_at", nullable = false, updatable = false)
    private LocalDateTime invitedAt;

    @PrePersist
    protected void onCreate() {
        if (this.invitedAt == null) {
            this.invitedAt = LocalDateTime.now();
        }
    }
}