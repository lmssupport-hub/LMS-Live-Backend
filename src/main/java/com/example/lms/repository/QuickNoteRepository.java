package com.example.lms.repository;

import com.example.lms.entity.QuickNoteEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuickNoteRepository extends JpaRepository<QuickNoteEntity, Long> {

    List<QuickNoteEntity> findByUserIdAndCourseIdOrderByUpdatedAtDesc(Long userId, Long courseId);

    Optional<QuickNoteEntity> findByUserIdAndCourseIdAndNoteKey(Long userId, Long courseId, String noteKey);

    long countByUserIdAndCourseId(Long userId, Long courseId);
}