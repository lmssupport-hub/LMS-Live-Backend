package com.example.lms.repository;

import com.example.lms.entity.CertificateHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CertificateHistoryRepository extends JpaRepository<CertificateHistoryEntity, Long> {
}