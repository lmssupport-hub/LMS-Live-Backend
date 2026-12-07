package com.example.lms.repository;

import com.example.lms.entity.CourseCertificateEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CourseCertificateRepository extends JpaRepository<CourseCertificateEntity, Long> {

    Optional<CourseCertificateEntity> findByCourseId(Long courseId);

    /** Removes the course's own setup (the course then falls back to the organization design). */
    long deleteByCourseId(Long courseId);
}