package com.example.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A quiz attempt as it stood when its course was restarted for a certificate renewal, so old scores stay available.
 * certificate_number is the certificate that was being renewed (issued_certificates / certificate_history).
 */
@Entity
@Table(
        name = "quiz_attempt_history",
        indexes = @Index(name = "idx_quiz_attempt_history_user_course", columnList = "user_id, course_id")
)
@Getter
@Setter
@NoArgsConstructor
public class QuizAttemptHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    @Column(name = "certificate_number", nullable = false, length = 40)
    private String certificateNumber;

    @Column(name = "section_id", nullable = false)
    private Long sectionId;

    @Column(name = "bank_id", nullable = false)
    private Long bankId;

    /** Copied, so it still reads correctly if the quiz is renamed or deleted. */
    @Column(name = "bank_name")
    private String bankName;

    @Column(name = "attempt_number")
    private Integer attemptNumber;

    @Column(name = "status", length = 20)
    private String status;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "score")
    private Integer score;

    @Column(name = "max_score")
    private Integer maxScore;

    @Column(name = "archived_at", nullable = false)
    private LocalDateTime archivedAt;
}