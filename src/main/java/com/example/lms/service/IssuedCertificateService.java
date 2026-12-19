package com.example.lms.service;

import com.example.lms.dto.MyCertificateDto;
import com.example.lms.entity.CertificateHistoryEntity;
import com.example.lms.entity.CourseEntity;
import com.example.lms.entity.EnrollmentEntity;
import com.example.lms.entity.EnrollmentStatus;
import com.example.lms.entity.IssuedCertificateEntity;
import com.example.lms.entity.User;
import com.example.lms.exception.ApiException;
import com.example.lms.repository.CertificateHistoryRepository;
import com.example.lms.repository.CourseRepository;
import com.example.lms.repository.EnrollmentRepository;
import com.example.lms.repository.IssuedCertificateRepository;
import com.example.lms.repository.OrganizationDetailsRepository;
import com.example.lms.util.AfterCommit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * "My Certificate" for a learner.
 *
 * A certificate exists for every course the learner has COMPLETED (course_enrollments.status = COMPLETED).
 * It is issued the first time the learner opens My Certificate after completing (see syncCompleted), so
 * courses completed before this feature existed get their certificate too. The completion date is the
 * enrollment's completedAt.
 *
 * Renewal: an expired certificate can be renewed (a paid course has to be paid again). That archives the quiz
 * results and resets the course for the learner (CertificateRenewalService); once the course is completed again the certificate is re-issued with a new number and new dates.
 */
@Service
public class IssuedCertificateService {

    private static final Logger log = LoggerFactory.getLogger(IssuedCertificateService.class);

    /** A certificate issued for a course completed within this many days is announced by mail. */
    private static final int MAIL_WINDOW_DAYS = 7;

    private final CourseAccessService courseAccess;
    private final EnrollmentRepository enrollmentRepository;
    private final CourseRepository courseRepository;
    private final OrganizationDetailsRepository organizationRepository;
    private final IssuedCertificateRepository certificateRepository;
    private final CourseCertificateService courseCertificateService;
    private final CertificateHistoryRepository historyRepository;
    private final CertificateRenewalService renewalService;
    private final PasswordResetEmailService emailService;

    public IssuedCertificateService(CourseAccessService courseAccess,
                                    EnrollmentRepository enrollmentRepository,
                                    CourseRepository courseRepository,
                                    OrganizationDetailsRepository organizationRepository,
                                    IssuedCertificateRepository certificateRepository,
                                    CourseCertificateService courseCertificateService,
                                    CertificateHistoryRepository historyRepository,
                                    CertificateRenewalService renewalService,
                                    PasswordResetEmailService emailService) {
        this.courseAccess = courseAccess;
        this.enrollmentRepository = enrollmentRepository;
        this.courseRepository = courseRepository;
        this.organizationRepository = organizationRepository;
        this.certificateRepository = certificateRepository;
        this.courseCertificateService = courseCertificateService;
        this.historyRepository = historyRepository;
        this.renewalService = renewalService;
        this.emailService = emailService;
    }

    /** The caller's certificates, newest first (issues any that are missing first). */
    @Transactional
    public List<MyCertificateDto.ListItem> listMine() {
        User learner = courseAccess.currentUser();
        syncCompleted(learner);
        LocalDateTime now = LocalDateTime.now();
        List<IssuedCertificateEntity> mine = certificateRepository.findByUserIdOrderByIssuedAtDescIdDesc(learner.getId());
        Set<Long> paidCourses = courseRepository
                .findAllById(mine.stream().map(IssuedCertificateEntity::getCourseId).toList()).stream()
                .filter(CourseEntity::isPaid)
                .map(CourseEntity::getId)
                .collect(Collectors.toSet());
        return mine.stream()
                .map(c -> toListItem(c, now, paidCourses.contains(c.getCourseId())))
                .toList();
    }

    /**
     * Restarts the course of an EXPIRED certificate. Calling it again while the renewal is running changes nothing,
     * so the learner never loses the progress made since the first Renew.
     */
    @Transactional
    public void renew(Long certificateId) {
        User learner = courseAccess.currentUser();
        IssuedCertificateEntity c = certificateRepository.findByIdAndUserId(certificateId, learner.getId())
                .orElseThrow(() -> new ApiException("Certificate not found.", HttpStatus.NOT_FOUND));
        LocalDateTime now = LocalDateTime.now();
        if (!CertificateValidity.isExpired(c.getExpiresAt(), now)) {
            throw new ApiException("A certificate can be renewed only after it expires.", HttpStatus.CONFLICT);
        }
        // the course must still exist, be published and have this learner enrolled
        CourseEntity course = courseAccess.requireReadableCourse(c.getCourseId());
        if (c.getRenewalStartedAt() != null) {
            return;
        }
        if (course.isPaid()) {
            // the payment starts the renewal (CoursePaymentService.purchase)
            throw new ApiException("Please pay for the course to renew this certificate.", HttpStatus.PAYMENT_REQUIRED);
        }
        renewalService.start(c);
    }

    /** One certificate of the caller (never someone else's) with the design to draw it with. */
    @Transactional(readOnly = true)
    public MyCertificateDto.Detail getMine(Long certificateId) {
        User learner = courseAccess.currentUser();
        IssuedCertificateEntity c = certificateRepository.findByIdAndUserId(certificateId, learner.getId())
                .orElseThrow(() -> new ApiException("Certificate not found.", HttpStatus.NOT_FOUND));
        return MyCertificateDto.Detail.builder()
                .id(c.getId())
                .courseId(c.getCourseId())
                .courseName(c.getCourseName())
                .learnerName(c.getLearnerName())
                .organizationName(c.getOrganizationName())
                .certificateNumber(c.getCertificateNumber())
                .issuedAt(c.getIssuedAt())
                .expiresAt(c.getExpiresAt())
                .expired(CertificateValidity.isExpired(c.getExpiresAt(), LocalDateTime.now()))
                // the course's own design when it has one, otherwise the organization's
                .template(courseCertificateService.resolveTemplate(c.getOrganizationId(), c.getCourseId()).orElse(null))
                .build();
    }

    // ------------------------------------------------------------------

    /** Issues the missing certificates, and re-issues those whose renewal course has been completed. */
    private void syncCompleted(User learner) {
        Map<Long, IssuedCertificateEntity> have = certificateRepository
                .findByUserIdOrderByIssuedAtDescIdDesc(learner.getId()).stream()
                .collect(Collectors.toMap(IssuedCertificateEntity::getCourseId, Function.identity()));
        for (EnrollmentEntity enrollment : enrollmentRepository.findByUserId(learner.getId())) {
            if (enrollment.getStatus() != EnrollmentStatus.COMPLETED) {
                continue;
            }
            IssuedCertificateEntity existing = have.get(enrollment.getCourseId());
            if (existing != null && !renewalCompleted(existing, enrollment)) {
                continue;
            }
            CourseEntity course = courseRepository.findById(enrollment.getCourseId()).orElse(null);
            if (course == null) {
                log.warn("Skipping certificate: course {} no longer exists (user {})", enrollment.getCourseId(), learner.getId());
                continue;
            }
            if (existing != null) {
                archive(existing);
            }
            LocalDateTime completedAt = enrollment.getCompletedAt() != null ? enrollment.getCompletedAt() : LocalDateTime.now();
            issue(existing != null ? existing : new IssuedCertificateEntity(), learner, course, completedAt);
            // Only a recent completion is mailed: courses completed long before this mail existed
            // get their certificate silently instead of one mail per old course.
            if (completedAt.isAfter(LocalDateTime.now().minusDays(MAIL_WINDOW_DAYS))) {
                notifyCertificateIssued(learner, course);
            }
        }
    }

    /** "Certificate issued" mail with the course thumbnail. After the commit, on its own thread; a failure is only logged. */
    private void notifyCertificateIssued(User learner, CourseEntity course) {
        String email = learner.getEmail();
        if (email == null || email.isBlank()) {
            return;
        }
        String name = learner.getFirstName() == null || learner.getFirstName().isBlank() ? "there" : learner.getFirstName().trim();
        String courseName = course.getName();
        String thumbnailUrl = course.getThumbnailUrl();
        Long courseId = course.getId();
        AfterCommit.runAsync(() -> {
            try {
                emailService.sendCertificateIssuedEmail(email, name, courseName, thumbnailUrl);
            } catch (RuntimeException e) {
                log.warn("Certificate mail was not sent. courseId={}: {}", courseId, e.getMessage());
            }
        });
    }

    private static boolean renewalCompleted(IssuedCertificateEntity c, EnrollmentEntity enrollment) {
        return c.getRenewalStartedAt() != null
                && enrollment.getCompletedAt() != null
                && !enrollment.getCompletedAt().isBefore(c.getRenewalStartedAt());
    }

    private void archive(IssuedCertificateEntity c) {
        CertificateHistoryEntity old = new CertificateHistoryEntity();
        old.setUserId(c.getUserId());
        old.setCourseId(c.getCourseId());
        old.setOrganizationId(c.getOrganizationId());
        old.setCertificateNumber(c.getCertificateNumber());
        old.setIssuedAt(c.getIssuedAt());
        old.setExpiresAt(c.getExpiresAt());
        historyRepository.save(old);
    }

    private MyCertificateDto.ListItem toListItem(IssuedCertificateEntity c, LocalDateTime now, boolean paidCourse) {
        CertificateValidity.State state = CertificateValidity.stateOf(c.getExpiresAt(), now);
        return MyCertificateDto.ListItem.builder()
                .id(c.getId())
                .courseId(c.getCourseId())
                .courseName(c.getCourseName())
                .certificateNumber(c.getCertificateNumber())
                .issuedAt(c.getIssuedAt())
                .expiresAt(c.getExpiresAt())
                .expired(CertificateValidity.isExpired(c.getExpiresAt(), now))
                .status(state.status().name())
                .daysLeft(state.daysLeft())
                .overdueDays(state.overdueDays())
                .renewalInProgress(c.getRenewalStartedAt() != null)
                .paymentRequired(paidCourse && CertificateRenewalService.awaitsRenewal(c, now))
                .build();
    }

    /** Fills a new row, or an existing one being renewed, with today's course, design validity and next number. */
    private void issue(IssuedCertificateEntity c, User learner, CourseEntity course, LocalDateTime completedAt) {
        Long organizationId = PackageService.resolveOwnerId(learner);

        c.setRenewalStartedAt(null);
        c.setExpiresAt(null);
        c.setUserId(learner.getId());
        c.setCourseId(course.getId());
        c.setOrganizationId(organizationId);
        c.setLearnerName((learner.getFirstName() + " " + learner.getLastName()).trim());
        c.setCourseName(course.getName());
        c.setOrganizationName(organizationRepository.findByUserId(organizationId)
                .map(o -> o.getOrganizationName()).orElse(null));
        c.setIssuedAt(completedAt);
        // Expiry = issue date + the validity of the course's setup (or the organization's); no validity = never expires.
        courseCertificateService.resolveTemplate(organizationId, course.getId())
                .ifPresent(t -> c.setExpiresAt(CertificateValidity.expiryOf(completedAt, t.getValidityValue(), t.getValidityUnit())));
        // Per-organization number: every organization counts 1, 2, 3... on its own.
        // The organization is locked while the next number is taken, so the same number is never given twice.
        certificateRepository.lockOrganization(organizationId);
        int next = certificateRepository.findMaxSequenceNo(organizationId) + 1;
        c.setSequenceNo(next);
        c.setCertificateNumber(String.format("CERT-%d-%d-%06d", organizationId, completedAt.getYear(), next));
        certificateRepository.saveAndFlush(c);
    }
}