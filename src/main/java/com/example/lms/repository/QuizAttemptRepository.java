package com.example.lms.repository;

import com.example.lms.entity.QuizAttemptEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QuizAttemptRepository extends JpaRepository<QuizAttemptEntity, Long> {

    Optional<QuizAttemptEntity> findByUserIdAndBankId(Long userId, Long bankId);

    /** Row lock for Finish: two parallel Finish calls (double click, two tabs, auto-submit + click) are processed one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM QuizAttemptEntity a WHERE a.userId = :userId AND a.bankId = :bankId")
    Optional<QuizAttemptEntity> findForUpdate(@Param("userId") Long userId, @Param("bankId") Long bankId);

    List<QuizAttemptEntity> findByUserIdAndCourseId(Long userId, Long courseId);
}