package com.example.lms.service;

import com.example.lms.dto.ContactDto;

public interface PasswordResetEmailService {

    void sendResetLinkEmail(String toEmail, String resetLink, int expiryMinutes);

    void sendInviteEmail(String toEmail, String signupLink, String roleName, int expiryMinutes);

    /** Bulk import: tells the new user an account exists and lets them set their own password. */
    void sendWelcomeSetPasswordEmail(String toEmail, String setPasswordLink, String roleName, int expiryMinutes);

    /** 2FA one-time code. {@code actionLabel} is shown in the mail, e.g. "log in to your account". */
    void sendOtpEmail(String toEmail, String userName, String otp, String actionLabel, int expiryMinutes);

    /** Sent right after a successful sign-up. */
    void sendSignupWelcomeEmail(String toEmail, String userName);

    /**
     * An admin picked the learner for a course; the learner enrols from the course list. {@code priceText} is the course fee as shown in the course list
     * (e.g. "$14"), or null for a free course; {@code thumbnailUrl} may be null.
     */
    void sendCourseEnrollmentEmail(String toEmail, String userName, String courseName,
                                   String thumbnailUrl, String priceText);

    /** "Contact Us" notification. Reply-To is the visitor, so "Reply" in the mail client answers them. */
    void sendContactNotificationEmail(String toEmail, ContactDto.Request enquiry);

    /** A new package was created: tells an admin about the new plan (special-offer mail). */
    void sendNewPackageOfferEmail(String toEmail, String userName, String packageName);

    /**
     * The learner enrolled himself in a course. {@code paidText} is what he paid (e.g. "$14"), or null for a
     * free course; {@code thumbnailUrl} may be null.
     */
    void sendSelfEnrollmentEmail(String toEmail, String userName, String courseName,
                                 String thumbnailUrl, String paidText);

    /** The learner completed a course and his certificate was issued. {@code thumbnailUrl} may be null. */
    void sendCertificateIssuedEmail(String toEmail, String userName, String courseName, String thumbnailUrl);
}