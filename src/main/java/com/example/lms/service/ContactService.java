package com.example.lms.service;

import com.example.lms.dto.ContactDto;
import com.example.lms.entity.ContactEnquiryEntity;
import com.example.lms.entity.User;
import com.example.lms.repository.ContactEnquiryRepository;
import com.example.lms.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Saves a "Contact Us" enquiry and mails the Super Admin.
 *
 * Deliberately NOT @Transactional: save() commits on its own, so a mail outage can never roll the
 * enquiry back (and no DB connection is held while calling the mail API).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ContactService {

    private final ContactEnquiryRepository contactEnquiryRepository;
    private final UserRepository userRepository;
    private final PasswordResetEmailService emailService;

    /** Optional: send to this address instead of the SUPER_ADMIN accounts' e-mails. */
    @Value("${app.contact.notify-email:}")
    private String notifyEmail;

    public void submit(ContactDto.Request request) {
        ContactEnquiryEntity enquiry = contactEnquiryRepository.save(ContactEnquiryEntity.builder()
                .name(request.getName())
                .email(request.getEmail())
                .message(request.getMessage())
                .build());

        List<String> recipients = recipients();
        if (recipients.isEmpty()) {
            log.warn("Contact enquiry {} saved, but there is no Super Admin e-mail to notify", enquiry.getId());
            return;
        }

        boolean notified = false;
        for (String recipient : recipients) {
            try {
                emailService.sendContactNotificationEmail(recipient, request);
                notified = true;
            } catch (RuntimeException e) {
                log.error("Contact enquiry {} saved, but a notification mail failed", enquiry.getId(), e);
            }
        }

        if (notified) {
            enquiry.setNotified(true);
            contactEnquiryRepository.save(enquiry);
        }
    }

    private List<String> recipients() {
        if (notifyEmail != null && !notifyEmail.isBlank()) {
            return List.of(notifyEmail.trim());
        }
        return userRepository.findByRoleIgnoreCaseAndActiveTrue("SUPER_ADMIN").stream()
                // an invited team member is never the app owner (same rule as JwtAuthenticationFilter)
                .filter(user -> user.getCompanyAdminId() == null && !user.isDeleted())
                .map(User::getEmail)
                .toList();
    }
}