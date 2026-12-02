package com.example.lms.repository;

import com.example.lms.entity.ContactEnquiryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContactEnquiryRepository extends JpaRepository<ContactEnquiryEntity, Long> {
}