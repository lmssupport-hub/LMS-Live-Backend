package com.example.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** A user's private note on a course. Plain ids (no FK), like content_progress. */
@Entity
@Table(
        name = "quick_notes",
        uniqueConstraints = @UniqueConstraint(name = "uk_quick_note_user_course_key",
                columnNames = {"user_id", "course_id", "note_key"})
)
@Getter
@Setter
@NoArgsConstructor
public class QuickNoteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "course_id", nullable = false)
    private Long courseId;

    /** The section that was open when the note was created. */
    @Column(name = "section_id")
    private Long sectionId;

    /** Id chosen by the browser, so saving the same note twice updates one row. */
    @Column(name = "note_key", nullable = false, length = 40)
    private String noteKey;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}