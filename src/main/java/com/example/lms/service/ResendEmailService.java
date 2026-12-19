package com.example.lms.service;

import com.example.lms.dto.ContactDto;
import com.example.lms.exception.ApiException;
import com.example.lms.mail.CertificateIssuedEmailTemplate;
import com.example.lms.mail.CourseEnrollmentEmailTemplate;
import com.example.lms.mail.InviteEmailTemplate;
import com.example.lms.mail.OfferEmailTemplate;
import com.example.lms.mail.OtpEmailTemplate;
import com.example.lms.mail.SelfEnrollmentEmailTemplate;
import com.example.lms.mail.WelcomeEmailTemplate;
import io.netty.channel.ChannelOption;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.HtmlUtils;
import reactor.netty.http.client.HttpClient;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;


@Slf4j
@Service
@RequiredArgsConstructor
public class ResendEmailService implements PasswordResetEmailService {

    @Value("${resend.api-key}")
    private String apiKey;

    @Value("${resend.base-url}")
    private String baseUrl;

    @Value("${resend.from-email}")
    private String fromEmail;

    @Value("${resend.from-name}")
    private String fromName;

    @Value("${resend.timeout-ms:5000}")
    private long timeoutMs;

    @Value("${resend.max-retries:1}")
    private int maxRetries;

    private final InviteEmailTemplate inviteEmailTemplate;
    private final OtpEmailTemplate otpEmailTemplate;
    private final WelcomeEmailTemplate welcomeEmailTemplate;
    private final CourseEnrollmentEmailTemplate courseEnrollmentEmailTemplate;
    private final OfferEmailTemplate offerEmailTemplate;
    private final SelfEnrollmentEmailTemplate selfEnrollmentEmailTemplate;
    private final CertificateIssuedEmailTemplate certificateIssuedEmailTemplate;

    private WebClient webClient;

    @PostConstruct
    void init() {
        requireNonBlank(apiKey, "resend.api-key");
        requireNonBlank(baseUrl, "resend.base-url");
        requireNonBlank(fromEmail, "resend.from-email");
        requireNonBlank(fromName, "resend.from-name");

        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) timeoutMs)
                .responseTimeout(Duration.ofMillis(timeoutMs));

        this.webClient = WebClient.builder()
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    private void requireNonBlank(String value, String propertyName) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Required configuration property '" + propertyName + "' is missing or blank. " +
                            "Set it via application.yml or an environment variable before starting the app.");
        }
    }

    @Override
    public void sendResetLinkEmail(String toEmail, String resetLink, int expiryMinutes) {
        String subject = "Reset your LMS password";
        String html = buildResetLinkHtml(resetLink, expiryMinutes);
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", subject,
                "html", html
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to process the request. Please try again later.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // NEW - used by InviteService for the "Invite People" flow. Same
    // webClient/retry/timeout plumbing as sendResetLinkEmail above.
    @Override
    public void sendInviteEmail(String toEmail, String signupLink, String roleName, int expiryMinutes) {
        String subject = "Invitation for joining our team";
        String html = inviteEmailTemplate.html(signupLink, roleName, expiryMinutes);
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", subject,
                "html", html,
                "text", inviteEmailTemplate.text(signupLink, roleName, expiryMinutes)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend invite email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the invite. Please try again later.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // NEW - Bulk import users: account already exists, user only has to set a password.
    @Override
    public void sendWelcomeSetPasswordEmail(String toEmail, String setPasswordLink, String roleName, int expiryMinutes) {
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", "Your LMS account is ready - set your password",
                "html", buildWelcomeHtml(setPasswordLink, roleName, expiryMinutes)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend welcome email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the welcome email.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // Admin picked the learner for a course: a notification only (the learner enrols from his own course list).
    // Subject carries the course name.
    @Override
    public void sendCourseEnrollmentEmail(String toEmail, String userName, String courseName,
                                          String thumbnailUrl, String priceText) {
        // A course name with a line break must not be able to break the subject line.
        String subjectCourse = courseName.replaceAll("[\\r\\n\\p{Cntrl}]+", " ").trim();
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", "Course Invitation: " + subjectCourse,
                "html", courseEnrollmentEmailTemplate.html(userName, courseName, thumbnailUrl, priceText),
                "text", courseEnrollmentEmailTemplate.text(userName, courseName, priceText)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend course notification email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the course notification email.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // The learner completed a course: "your certificate is ready" mail with the course thumbnail.
    @Override
    public void sendCertificateIssuedEmail(String toEmail, String userName, String courseName, String thumbnailUrl) {
        // A course name with a line break must not be able to break the subject line.
        String subjectCourse = courseName.replaceAll("[\\r\\n\\p{Cntrl}]+", " ").trim();
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", "Certificate Issued: " + subjectCourse,
                "html", certificateIssuedEmailTemplate.html(userName, courseName, thumbnailUrl),
                "text", certificateIssuedEmailTemplate.text(userName, courseName)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend certificate email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the certificate email.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // NEW - 2FA one-time code (login / enable / disable). Same webClient/retry/timeout plumbing as above.
    // The OTP is never logged - only the masked recipient.
    @Override
    public void sendOtpEmail(String toEmail, String userName, String otp, String actionLabel, int expiryMinutes) {
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", "Your LMS verification code",
                "html", otpEmailTemplate.html(userName, otp, actionLabel, expiryMinutes),
                "text", otpEmailTemplate.text(userName, otp, expiryMinutes)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend OTP email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the verification code. Please try again later.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // Sign-up completed. Same webClient/retry/timeout plumbing as above.
    @Override
    public void sendSignupWelcomeEmail(String toEmail, String userName) {
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", "Welcome to Vativa Hub",
                "html", welcomeEmailTemplate.html(userName),
                "text", welcomeEmailTemplate.text(userName)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend welcome email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the welcome email.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // Learner enrolled himself (free course, or paid course after payment). Subject carries the course name.
    @Override
    public void sendSelfEnrollmentEmail(String toEmail, String userName, String courseName,
                                        String thumbnailUrl, String paidText) {
        // A course name with a line break must not be able to break the subject line.
        String subjectCourse = courseName.replaceAll("[\\r\\n\\p{Cntrl}]+", " ").trim();
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", "You're enrolled: " + subjectCourse,
                "html", selfEnrollmentEmailTemplate.html(userName, courseName, thumbnailUrl, paidText),
                "text", selfEnrollmentEmailTemplate.text(userName, courseName, paidText)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend self-enrollment email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the enrollment email.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // New package created -> special-offer mail to an admin. Same webClient/retry/timeout plumbing as above.
    @Override
    public void sendNewPackageOfferEmail(String toEmail, String userName, String packageName) {
        // A package name is letters only, but a line break must never be able to break the subject line.
        String subjectName = packageName.replaceAll("[\\r\\n\\p{Cntrl}]+", " ").trim();
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "subject", "Special offer: new " + subjectName + " plan on Vativa Hub",
                "html", offerEmailTemplate.html(userName, packageName),
                "text", offerEmailTemplate.text(userName, packageName)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend offer email dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the offer email.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // "Contact Us" -> Super Admin. reply_to = the visitor, so the Super Admin just presses Reply.
    @Override
    public void sendContactNotificationEmail(String toEmail, ContactDto.Request enquiry) {
        Map<String, Object> payload = Map.of(
                "from", fromName + " <" + fromEmail + ">",
                "to", new String[]{toEmail},
                "reply_to", enquiry.getEmail(),
                // no line breaks from user input in a mail header
                "subject", "New contact enquiry from " + enquiry.getName().replaceAll("[\\r\\n]+", " "),
                "html", buildContactHtml(enquiry)
        );

        try {
            webClient.post()
                    .uri("")
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(300))
                            .filter(this::isRetryable))
                    .block(Duration.ofMillis(timeoutMs * (maxRetries + 1)));
        } catch (Exception e) {
            log.error("Resend contact notification dispatch failed for {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException("Unable to send the notification.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    // Every value is visitor input from a public form, so all of it is HTML-escaped.
    private String buildContactHtml(ContactDto.Request enquiry) {
        return "<div style=\"font-family:sans-serif\">"
                + "<h2>New contact enquiry</h2>"
                + "<p><b>Name:</b> " + HtmlUtils.htmlEscape(enquiry.getName()) + "</p>"
                + "<p><b>Email:</b> " + HtmlUtils.htmlEscape(enquiry.getEmail()) + "</p>"
                // white-space:pre-wrap keeps the visitor's line breaks
                + "<p><b>Message:</b></p>"
                + "<p style=\"white-space:pre-wrap\">" + HtmlUtils.htmlEscape(enquiry.getMessage()) + "</p>"
                + "<p>Reply to this e-mail to answer them directly.</p>"
                + "</div>";
    }

    private boolean isRetryable(Throwable throwable) {
        if (throwable instanceof WebClientRequestException) {
            return true;
        }
        if (throwable instanceof WebClientResponseException responseException) {
            return responseException.getStatusCode().is5xxServerError();
        }
        return false;
    }

    private String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "[unknown]";
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***" + email.substring(Math.max(at, 0));
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    private String buildResetLinkHtml(String resetLink, int expiryMinutes) {
        return "<div style=\"font-family:sans-serif\">"
                + "<h2>Reset your password</h2>"
                + "<p>Click the button below to reset your LMS password:</p>"
                + "<p><a href=\"" + resetLink + "\" "
                + "style=\"display:inline-block;padding:10px 20px;background:#2563eb;"
                + "color:#ffffff;text-decoration:none;border-radius:6px;\">Reset Password</a></p>"
                + "<p>Or copy and paste this link into your browser:<br>" + resetLink + "</p>"
                + "<p>This link expires in " + expiryMinutes + " minutes. "
                + "If you did not request this, you can ignore this email.</p>"
                + "</div>";
    }

    private String buildWelcomeHtml(String link, String roleName, int expiryMinutes) {
        int expiryHours = Math.max(1, expiryMinutes / 60);
        return "<div style=\"font-family:sans-serif\">"
                + "<h2>Welcome to LMS</h2>"
                + "<p>An account has been created for you as <b>" + roleName + "</b>.</p>"
                + "<p><a href=\"" + link + "\" "
                + "style=\"display:inline-block;padding:10px 20px;background:#4694A4;"
                + "color:#ffffff;text-decoration:none;border-radius:6px;\">Set your password</a></p>"
                + "<p>Or copy and paste this link into your browser:<br>" + link + "</p>"
                + "<p>This link expires in " + expiryHours + " hours. After that, use "
                + "\"Forgot password\" on the login page.</p>"
                + "</div>";
    }

}