package com.example.lms.repository;

import com.example.lms.entity.QuizAnswerHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizAnswerHistoryRepository extends JpaRepository<QuizAnswerHistoryEntity, Long> {
}