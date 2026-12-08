package com.example.lms.service;

import com.example.lms.entity.IssuedCertificateEntity;
import com.example.lms.entity.EnrollmentStatus;
import com.example.lms.entity.QuestionBankEntities.QuestionBankEntity;
import com.example.lms.entity.QuestionBankEntities.QuestionEntity;
import com.example.lms.entity.QuestionBankEntities.QuestionOptionEntity;
import com.example.lms.entity.QuizAnswerEntity;
import com.example.lms.entity.QuizAnswerHistoryEntity;
import com.example.lms.entity.QuizAttemptEntity;
import com.example.lms.entity.QuizAttemptHistoryEntity;
import com.example.lms.repository.ContentProgressRepository;
import com.example.lms.repository.EnrollmentRepository;
import com.example.lms.repository.IssuedCertificateRepository;
import com.example.lms.repository.QuestionBankRepository;
import com.example.lms.repository.QuestionRepository;
import com.example.lms.repository.QuizAnswerHistoryRepository;
import com.example.lms.repository.QuizAnswerRepository;
import com.example.lms.repository.QuizAttemptHistoryRepository;
import com.example.lms.repository.QuizAttemptRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Starts the renewal of an expired certificate. Used by Renew (free course) and by the course payment (paid course).
 * The old quiz scores and answers are copied to the history tables before the course is reset.
 */
@Service
public class CertificateRenewalService {

    private final IssuedCertificateRepository certificateRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final ContentProgressRepository contentProgressRepository;
    private final QuizAttemptRepository attemptRepository;
    private final QuizAnswerRepository answerRepository;
    private final QuizAttemptHistoryRepository attemptHistoryRepository;
    private final QuizAnswerHistoryRepository answerHistoryRepository;
    private final QuestionBankRepository bankRepository;
    private final QuestionRepository questionRepository;

    public CertificateRenewalService(IssuedCertificateRepository certificateRepository,
                                     EnrollmentRepository enrollmentRepository,
                                     ContentProgressRepository contentProgressRepository,
                                     QuizAttemptRepository attemptRepository,
                                     QuizAnswerRepository answerRepository,
                                     QuizAttemptHistoryRepository attemptHistoryRepository,
                                     QuizAnswerHistoryRepository answerHistoryRepository,
                                     QuestionBankRepository bankRepository,
                                     QuestionRepository questionRepository) {
        this.certificateRepository = certificateRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.contentProgressRepository = contentProgressRepository;
        this.attemptRepository = attemptRepository;
        this.answerRepository = answerRepository;
        this.attemptHistoryRepository = attemptHistoryRepository;
        this.answerHistoryRepository = answerHistoryRepository;
        this.bankRepository = bankRepository;
        this.questionRepository = questionRepository;
    }

    /** Expired and not renewed yet: for a paid course this is when a new payment is due. */
    public static boolean awaitsRenewal(IssuedCertificateEntity c, LocalDateTime now) {
        return c.getRenewalStartedAt() == null && CertificateValidity.isExpired(c.getExpiresAt(), now);
    }

    @Transactional(readOnly = true)
    public boolean hasCertificateAwaitingRenewal(Long userId, Long courseId) {
        return certificateRepository.findByUserIdAndCourseId(userId, courseId)
                .filter(c -> awaitsRenewal(c, LocalDateTime.now()))
                .isPresent();
    }

    /** Same, but the row stays locked until the payment commits, so two clicks on Pay cannot charge twice. */
    @Transactional
    public Optional<IssuedCertificateEntity> lockCertificateAwaitingRenewal(Long userId, Long courseId) {
        return certificateRepository.lockByUserIdAndCourseId(userId, courseId)
                .filter(c -> awaitsRenewal(c, LocalDateTime.now()));
    }

    /** Archives the quiz results, then clears progress and quizzes so the whole course is taken again. */
    @Transactional
    public void start(IssuedCertificateEntity c) {
        LocalDateTime now = LocalDateTime.now();
        Long userId = c.getUserId();
        Long courseId = c.getCourseId();

        List<QuizAttemptEntity> attempts = attemptRepository.findByUserIdAndCourseId(userId, courseId);
        for (QuizAttemptEntity attempt : attempts) {
            List<QuizAnswerEntity> answers = answerRepository.findByAttemptId(attempt.getId());
            archive(attempt, answers, c.getCertificateNumber(), now);
            answerRepository.deleteAll(answers);
        }
        attemptRepository.deleteAll(attempts);
        contentProgressRepository.deleteAll(contentProgressRepository.findByUserIdAndCourseId(userId, courseId));
        enrollmentRepository.findByCourseIdAndUserId(courseId, userId).ifPresent(e -> {
            e.setStatus(EnrollmentStatus.NOT_STARTED);
            e.setProgressPercent(0);
            e.setCompletedAt(null);
            enrollmentRepository.save(e);
        });

        c.setRenewalStartedAt(now);
        certificateRepository.save(c);
    }

    private void archive(QuizAttemptEntity attempt, List<QuizAnswerEntity> answers,
                         String certificateNumber, LocalDateTime now) {
        QuizAttemptHistoryEntity h = new QuizAttemptHistoryEntity();
        h.setUserId(attempt.getUserId());
        h.setCourseId(attempt.getCourseId());
        h.setCertificateNumber(certificateNumber);
        h.setSectionId(attempt.getSectionId());
        h.setBankId(attempt.getBankId());
        h.setBankName(bankRepository.findById(attempt.getBankId()).map(QuestionBankEntity::getName).orElse(null));
        h.setAttemptNumber(attempt.getAttemptNumber());
        h.setStatus(attempt.getStatus());
        h.setStartedAt(attempt.getStartedAt());
        h.setSubmittedAt(attempt.getSubmittedAt());
        h.setScore(attempt.getScore());
        h.setMaxScore(attempt.getMaxScore());
        h.setArchivedAt(now);
        Long historyId = attemptHistoryRepository.save(h).getId();

        for (QuizAnswerEntity answer : answers) {
            QuestionEntity question = questionRepository.findById(answer.getQuestionId()).orElse(null);
            QuizAnswerHistoryEntity a = new QuizAnswerHistoryEntity();
            a.setAttemptHistoryId(historyId);
            a.setQuestionId(answer.getQuestionId());
            a.setQuestionText(question == null ? null : question.getQuestionText());
            a.setOptionIds(answer.getOptionIds());
            a.setAnswerText(answerText(answer, question));
            answerHistoryRepository.save(a);
        }
    }

    /** What was typed, or the wording of the options that were picked. */
    private static String answerText(QuizAnswerEntity answer, QuestionEntity question) {
        if (answer.getOptionIds() == null || question == null) {
            return answer.getTextAnswer();
        }
        Set<String> picked = Arrays.stream(answer.getOptionIds().split(",")).map(String::trim).collect(Collectors.toSet());
        return question.getOptions().stream()
                .filter(o -> picked.contains(String.valueOf(o.getId())))
                .map(QuestionOptionEntity::getOptionText)
                .collect(Collectors.joining(" | "));
    }
}