package com.example.lms.service;

import com.example.lms.dto.EnrollmentDto;
import com.example.lms.entity.CourseEntity;
import com.example.lms.entity.CourseInvitationEntity;
import com.example.lms.entity.EnrollmentStatus;
import com.example.lms.exception.ApiException;
import com.example.lms.repository.CourseInvitationRepository;
import com.example.lms.repository.EnrollmentRepository;
import com.example.lms.repository.UserRepository;
import com.example.lms.util.AfterCommit;
import com.example.lms.util.OffsetPageable;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class EnrollmentService {

    private static final Logger log = LoggerFactory.getLogger(EnrollmentService.class);

    /** Upper bound per request: keeps the IN (...) lists and the transaction small. */
    static final int MAX_USERS_PER_REQUEST = 200;
    static final int MAX_ELIGIBLE_RESULTS = 100;
    static final String NOT_ENROLLED = "Not Enrolled";

    private final EnrollmentRepository enrollmentRepository;
    private final CourseInvitationRepository invitationRepository;
    private final CourseAccessService courseAccess;
    private final UserRepository userRepository;
    private final PasswordResetEmailService emailService;

    // ------------------------------------------------------------------
    // Enrolled Course List (M4F2)
    // ------------------------------------------------------------------

    /**
     * Enrolled learners first (A-Z), then invited learners who have not enrolled yet ("Not Enrolled", A-Z).
     * The two sources are paged as one list by row offset, so no page is ever short in the middle.
     */
    @Transactional(readOnly = true)
    public Page<EnrollmentDto.EnrolledLearnerResponse> getEnrolledLearners(Long courseId, Pageable pageable) {
        requireCourse(courseId);
        int page = pageable.getPageNumber();
        int size = pageable.getPageSize();
        long offset = (long) page * size;

        long enrolledCount = enrollmentRepository.countByCourseId(courseId);
        long invitedCount = invitationRepository.countNotEnrolled(courseId);

        List<EnrollmentDto.EnrolledLearnerResponse> rows = new ArrayList<>(size);
        if (offset < enrolledCount) {
            // Sorting is fixed inside the query; drop any client-supplied sort so it cannot break the join.
            enrollmentRepository.findEnrolledLearners(courseId, PageRequest.of(page, size))
                    .forEach(r -> rows.add(toResponse(r)));
        }
        int remaining = size - rows.size();
        if (remaining > 0 && invitedCount > 0) {
            long invitedOffset = Math.max(offset - enrolledCount, 0);
            invitationRepository.findNotEnrolled(courseId, new OffsetPageable(invitedOffset, remaining))
                    .forEach(r -> rows.add(toResponse(r)));
        }
        return new PageImpl<>(rows, PageRequest.of(page, size), enrolledCount + invitedCount);
    }

    /** Options for the Enroll User Form's User multi-select: active learners not yet enrolled or invited. */
    @Transactional(readOnly = true)
    public List<EnrollmentDto.EligibleUserResponse> getEligibleUsers(Long courseId, String search, int limit) {
        requireCourse(courseId);
        int size = Math.min(Math.max(limit, 1), MAX_ELIGIBLE_RESULTS);
        return enrollmentRepository
                .findEligibleLearners(courseId, courseAccess.currentOrganizationId(), escapeLike(search), PageRequest.of(0, size))
                .stream()
                .map(r -> EnrollmentDto.EligibleUserResponse.builder()
                        .id(r.getId())
                        .name(fullName(r.getFirstName(), r.getLastName()))
                        .email(r.getEmail())
                        .build())
                .toList();
    }

    // ------------------------------------------------------------------
    // Enroll (M4F1)
    // ------------------------------------------------------------------

    /**
     * Admin picks learners in the Enroll User form. This does NOT enrol anybody: it records an invitation
     * (shown as "Not Enrolled" in the list) and sends each selected learner a notification mail about the
     * course. The learner then enrols (and pays, for a paid course) from his own course list - see
     * CoursePaymentService.purchase.
     */
    @Transactional
    public EnrollmentDto.EnrollmentActionResponse enrollUsers(Long courseId, List<Long> rawUserIds) {
        CourseEntity course = requireCourse(courseId);
        Set<Long> userIds = normalize(rawUserIds);

        // Server-side eligibility: ids must be real, active learners (never trust the client's list).
        if (enrollmentRepository.countEligibleLearners(userIds, courseAccess.currentOrganizationId()) != userIds.size()) {
            throw new ApiException("One or more selected users are not eligible for enrollment.", HttpStatus.BAD_REQUEST);
        }

        // Already enrolled => the form was stale (the learner enrolled in the meantime): nothing to notify about.
        if (!enrollmentRepository.findEnrolledUserIds(courseId, userIds).isEmpty()) {
            throw new ApiException(
                    "One or more selected users are already enrolled in this course. Please refresh and try again.",
                    HttpStatus.CONFLICT);
        }

        // Invited already => the form was stale (or the request was repeated): do not mail the learner twice.
        if (!invitationRepository.findInvitedUserIds(courseId, userIds).isEmpty()) {
            throw new ApiException(
                    "One or more selected users have already been notified. Please refresh and try again.",
                    HttpStatus.CONFLICT);
        }

        invitationRepository.saveAll(userIds.stream()
                .map(id -> CourseInvitationEntity.builder().courseId(courseId).userId(id).build())
                .toList());

        notifyLearners(course, userIds);

        return EnrollmentDto.EnrollmentActionResponse.builder()
                .courseId(courseId)
                .affectedCount(userIds.size())
                .build();
    }

    // ------------------------------------------------------------------
    // Resend the notification mail (More Actions -> Resend)
    // ------------------------------------------------------------------

    /** Sends the course mail again to learners who were invited but have not enrolled yet. */
    @Transactional(readOnly = true)
    public EnrollmentDto.EnrollmentActionResponse resendNotifications(Long courseId, List<Long> rawUserIds) {
        CourseEntity course = requireCourse(courseId);
        Set<Long> userIds = normalize(rawUserIds);

        Set<Long> pending = new java.util.HashSet<>(invitationRepository.findInvitedUserIds(courseId, userIds));
        pending.removeAll(enrollmentRepository.findEnrolledUserIds(courseId, userIds));
        if (pending.size() != userIds.size()) {
            throw new ApiException(
                    "The mail can only be resent to learners who are Not Enrolled. Please refresh and try again.",
                    HttpStatus.CONFLICT);
        }

        notifyLearners(course, userIds);

        return EnrollmentDto.EnrollmentActionResponse.builder()
                .courseId(courseId)
                .affectedCount(userIds.size())
                .build();
    }

    // ------------------------------------------------------------------
    // Unenroll (M4F1)
    // ------------------------------------------------------------------

    @Transactional
    public EnrollmentDto.EnrollmentActionResponse unenrollUsers(Long courseId, List<Long> rawUserIds) {
        requireCourse(courseId);
        Set<Long> userIds = normalize(rawUserIds);

        // A row is either an enrollment or an invitation that was never accepted ("Not Enrolled").
        Set<Long> known = new java.util.HashSet<>(enrollmentRepository.findEnrolledUserIds(courseId, userIds));
        known.addAll(invitationRepository.findInvitedUserIds(courseId, userIds));
        if (known.size() != userIds.size()) {
            // Someone else already removed one of them. Throwing rolls the whole delete back,
            // so the existing enrollment state is retained (SRS Edge Cases #5 / #7 / #10).
            throw new ApiException(
                    "One or more selected users are no longer enrolled in this course. Please refresh and try again.",
                    HttpStatus.CONFLICT);
        }
        enrollmentRepository.deleteByCourseIdAndUserIdIn(courseId, userIds);
        invitationRepository.deleteByCourseIdAndUserIdIn(courseId, userIds);
        int deleted = userIds.size();

        return EnrollmentDto.EnrollmentActionResponse.builder()
                .courseId(courseId)
                .affectedCount(deleted)
                .build();
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    /** CHANGED: the course must belong to the caller's organization (404 otherwise). */
    private CourseEntity requireCourse(Long courseId) {
        return courseAccess.requireCourseInOrganization(courseId);
    }

    private record Recipient(String email, String name) {}

    /**
     * Tells each learner about the course by mail. Only a notification: nothing is enrolled, the mail goes out
     * on its own thread after the transaction commits, and a failed mail is only logged.
     */
    private void notifyLearners(CourseEntity course, Collection<Long> userIds) {
        List<Recipient> recipients = userRepository.findAllById(userIds).stream()
                .filter(u -> u.getEmail() != null && !u.getEmail().isBlank())
                .map(u -> new Recipient(u.getEmail(), u.getFirstName() == null || u.getFirstName().isBlank()
                        ? "there" : u.getFirstName().trim()))
                .toList();
        Long courseId = course.getId();
        String courseName = course.getName();
        String thumbnailUrl = course.getThumbnailUrl();
        String priceText = priceText(course);

        AfterCommit.runAsync(() -> {
            for (Recipient r : recipients) {
                try {
                    emailService.sendCourseEnrollmentEmail(r.email(), r.name(), courseName, thumbnailUrl, priceText);
                } catch (RuntimeException e) {
                    log.warn("Course notification mail was not sent. courseId={}: {}", courseId, e.getMessage());
                }
            }
        });
    }

    /** Course fee as in the course list ("$14", "$14.50"); null for a free course. */
    private static String priceText(CourseEntity course) {
        BigDecimal price = course.getPrice();
        if (!course.isPaid() || price == null || price.signum() <= 0) {
            return null;
        }
        BigDecimal trimmed = price.stripTrailingZeros();
        return "$" + (trimmed.scale() <= 0 ? trimmed.toPlainString() : price.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }

    /** De-duplicates, rejects empty / null / oversized selections. Order is preserved. */
    private Set<Long> normalize(List<Long> rawUserIds) {
        if (rawUserIds == null || rawUserIds.isEmpty()) {
            throw new ApiException("Please select at least one user", HttpStatus.BAD_REQUEST);
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (Long id : rawUserIds) {
            if (id == null || id <= 0) {
                throw new ApiException("User is required.", HttpStatus.BAD_REQUEST);
            }
            ids.add(id);
        }
        if (ids.size() > MAX_USERS_PER_REQUEST) {
            throw new ApiException(
                    "You can select at most " + MAX_USERS_PER_REQUEST + " users at a time.", HttpStatus.BAD_REQUEST);
        }
        return ids;
    }

    /** Escapes LIKE wildcards using '!' (matches the "escape '!'" clause in the repository query). */
    private String escapeLike(String search) {
        if (search == null) return "";
        String s = search.trim();
        if (s.length() > 100) s = s.substring(0, 100);
        return s.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private String fullName(String first, String last) {
        return ((first == null ? "" : first) + " " + (last == null ? "" : last)).trim();
    }

    private EnrollmentDto.EnrolledLearnerResponse toResponse(EnrollmentRepository.EnrolledLearnerRow r) {
        LocalDate completionDate = r.getCompletedAt() == null ? null : r.getCompletedAt().toLocalDate();
        return EnrollmentDto.EnrolledLearnerResponse.builder()
                .enrollmentId(r.getEnrollmentId())
                .userId(r.getUserId())
                .userName(fullName(r.getFirstName(), r.getLastName()))
                .enrollmentDate(r.getEnrolledAt() == null ? null : r.getEnrolledAt().toLocalDate())
                .completionDate(completionDate)
                .expirationDate(r.getExpiresAt() == null ? null : r.getExpiresAt().toLocalDate())
                .progressPercent(r.getProgressPercent())
                .status(r.getStatus() == null ? EnrollmentStatus.NOT_STARTED.getLabel() : r.getStatus().getLabel())
                .scorePercent(r.getScorePercent())
                .build();
    }

    /** Invited but not enrolled yet: no enrollment id, date or score; status "Not Enrolled". */
    private EnrollmentDto.EnrolledLearnerResponse toResponse(CourseInvitationRepository.InvitedLearnerRow r) {
        return EnrollmentDto.EnrolledLearnerResponse.builder()
                .userId(r.getUserId())
                .userName(fullName(r.getFirstName(), r.getLastName()))
                .progressPercent(0)
                .status(NOT_ENROLLED)
                .build();
    }
}