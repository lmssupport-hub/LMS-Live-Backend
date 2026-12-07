package com.example.lms.service;

import com.example.lms.dto.CertificateTemplateDto;
import com.example.lms.dto.CourseCertificateDto;
import com.example.lms.entity.CertificateTemplateEntity;
import com.example.lms.entity.CourseCertificateEntity;
import com.example.lms.entity.CourseEntity;
import com.example.lms.entity.User;
import com.example.lms.exception.ApiException;
import com.example.lms.repository.CourseCertificateRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * The certificate setup of a single course (design + validity).
 *
 * A course may have its own setup (Organize page -> Add Activity -> Certificate). A course without one uses the
 * organization's design and validity (CertificateTemplateService), so existing courses keep working unchanged.
 * Only people who may manage the course certificate reach the admin methods (the controller checks the permission);
 * the course must belong to the caller's organization.
 */
@Service
public class CourseCertificateService {

    private static final Logger log = LoggerFactory.getLogger(CourseCertificateService.class);

    // Spring Boot 4 auto-configures Jackson 3 (tools.jackson), so there is no com.fasterxml ObjectMapper bean to inject
    // (same approach as EbookService / PermissionService). updatedAt is always null inside the stored JSON.
    private static final ObjectMapper JSON = new ObjectMapper();

    private final CourseCertificateRepository repository;
    private final CertificateTemplateService templateService;
    private final CourseAccessService courseAccess;

    public CourseCertificateService(CourseCertificateRepository repository,
                                    CertificateTemplateService templateService,
                                    CourseAccessService courseAccess) {
        this.repository = repository;
        this.templateService = templateService;
        this.courseAccess = courseAccess;
    }

    /** What the Certificate screen of the course opens with. */
    @Transactional(readOnly = true)
    public CourseCertificateDto.Response getForCourse(Long courseId) {
        CourseEntity course = courseAccess.requireCourseInOrganization(courseId);
        Optional<CertificateTemplateDto.Response> own = repository.findByCourseId(courseId).flatMap(this::toResponse);
        if (own.isPresent()) {
            return build(course, true, own.get());
        }
        CertificateTemplateDto.Response inherited = templateService.findForOrganization(courseAccess.currentOrganizationId())
                .map(CertificateTemplateMapper::toResponse)
                .orElse(null);
        return build(course, false, inherited);
    }

    /** Creates the course's own setup the first time and replaces it afterwards. */
    @Transactional
    public CourseCertificateDto.Response save(Long courseId, CertificateTemplateDto.SaveRequest request) {
        CourseEntity course = courseAccess.requireCourseInOrganization(courseId);
        User admin = courseAccess.currentUser();
        Long organizationId = courseAccess.currentOrganizationId();

        CertificateTemplateService.validate(request);

        // Normalise (trim, lower-case colours, blank image -> null) with the same mapper as the organization design.
        CertificateTemplateEntity scratch = new CertificateTemplateEntity();
        CertificateTemplateMapper.apply(request, scratch);
        CertificateTemplateDto.Response design = CertificateTemplateMapper.toResponse(scratch);
        design.setValidityValue(null);
        design.setValidityUnit(null);
        design.setUpdatedAt(null);

        CourseCertificateEntity entity = repository.findByCourseId(courseId).orElse(null);
        if (entity == null) {
            entity = new CourseCertificateEntity();
            entity.setCourseId(courseId);
            entity.setOrganizationId(organizationId);
        }
        entity.setDesignJson(write(design));
        entity.setValidityValue(request.getValidityValue());
        entity.setValidityUnit(request.getValidityUnit());
        entity.setUpdatedBy(admin.getId());
        try {
            CourseCertificateEntity saved = repository.saveAndFlush(entity);
            return build(course, true, toResponse(saved).orElseThrow());
        } catch (DataIntegrityViolationException e) {
            // two saves of a brand new setup at the same moment: the unique course row already exists
            throw new ApiException("The certificate was saved by someone else just now. Please try again.", HttpStatus.CONFLICT);
        }
    }

    /** Removes the course's own setup: the course goes back to the organization design and validity. */
    @Transactional
    public CourseCertificateDto.Response reset(Long courseId) {
        courseAccess.requireCourseInOrganization(courseId);
        repository.deleteByCourseId(courseId);
        return getForCourse(courseId);
    }

    /** Called when a course is deleted, so no orphan setup stays behind. */
    @Transactional
    public void deleteForCourse(Long courseId) {
        repository.deleteByCourseId(courseId);
    }

    /**
     * The design + validity a certificate of this course uses: the course's own setup when it has one, otherwise the
     * organization's. Empty = the admin never saved anything (the caller then uses the default design, never expires).
     * Used when a certificate is issued and when it is drawn for the learner.
     */
    @Transactional(readOnly = true)
    public Optional<CertificateTemplateDto.Response> resolveTemplate(Long organizationId, Long courseId) {
        Optional<CertificateTemplateDto.Response> own = repository.findByCourseId(courseId)
                .filter(c -> organizationId.equals(c.getOrganizationId()))
                .flatMap(this::toResponse);
        if (own.isPresent()) {
            return own;
        }
        return templateService.findForOrganization(organizationId).map(CertificateTemplateMapper::toResponse);
    }

    // ------------------------------------------------------------------

    private static CourseCertificateDto.Response build(CourseEntity course, boolean custom,
                                                        CertificateTemplateDto.Response template) {
        return CourseCertificateDto.Response.builder()
                .courseId(course.getId())
                .courseName(course.getName())
                .custom(custom)
                .template(template)
                .build();
    }

    /** Empty when the stored design cannot be read (the course then falls back to the organization design). */
    private Optional<CertificateTemplateDto.Response> toResponse(CourseCertificateEntity e) {
        try {
            CertificateTemplateDto.Response design =
                    JSON.readValue(e.getDesignJson(), CertificateTemplateDto.Response.class);
            design.setValidityValue(e.getValidityValue());
            design.setValidityUnit(e.getValidityUnit());
            design.setUpdatedAt(e.getUpdatedAt());
            return Optional.of(design);
        } catch (JsonProcessingException ex) {
            log.error("Unreadable certificate design for course {}; using the organization design.", e.getCourseId(), ex);
            return Optional.empty();
        }
    }

    private String write(CertificateTemplateDto.Response design) {
        try {
            return JSON.writeValueAsString(design);
        } catch (JsonProcessingException ex) {
            throw new ApiException("Could not save the certificate. Please try again.", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}