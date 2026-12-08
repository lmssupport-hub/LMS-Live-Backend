package com.example.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One answer of an archived quiz attempt, with the question and answer wording copied as the learner saw them. */
@Entity
@Table(
        name = "quiz_answer_history",
        indexes = @Index(name = "idx_quiz_answer_history_attempt", columnList = "attempt_history_id")
)
@Getter
@Setter
@NoArgsConstructor
public class QuizAnswerHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "attempt_history_id", nullable = false)
    private Long attemptHistoryId;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "question_text", columnDefinition = "TEXT")
    private String questionText;

    @Column(name = "option_ids", length = 500)
    private String optionIds;

    @Column(name = "answer_text", columnDefinition = "TEXT")
    private String answerText;
}