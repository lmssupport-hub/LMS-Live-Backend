package com.example.lms.controller;

import com.example.lms.dto.ApiResponse;
import com.example.lms.dto.CertificateTemplateDto;
import com.example.lms.dto.CourseCertificateDto;
import com.example.lms.service.CourseCertificateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * The certificate setup of one course (Organize page -> Add Activity -> Certificate): its own design and how long a
 * certificate stays valid. Needs the "Course Certificate" permission of Course Management (package + role).
 * Learners never use this; they get their certificates from /api/my-certificates.
 */
@RestController
@RequestMapping("/api/courses/{courseId}/certificate")
@SecurityRequirement(name = "bearerAuth")
@PreAuthorize("isAuthenticated()")
public class CourseCertificateController {

    private final CourseCertificateService service;

    public CourseCertificateController(CourseCertificateService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("@perm.can(authentication, 'COURSE_MGMT_CERTIFICATE', 'read')")
    @Operation(summary = "Get the certificate setup of a course (falls back to the organization design)")
    public ResponseEntity<ApiResponse<CourseCertificateDto.Response>> get(@PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success("Course certificate fetched successfully.", service.getForCourse(courseId)));
    }

    @PutMapping
    @PreAuthorize("@perm.can(authentication, 'COURSE_MGMT_CERTIFICATE', 'update')")
    @Operation(summary = "Save the certificate design and validity of a course")
    public ResponseEntity<ApiResponse<CourseCertificateDto.Response>> save(
            @PathVariable Long courseId,
            @Valid @RequestBody CertificateTemplateDto.SaveRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Course certificate saved successfully.", service.save(courseId, request)));
    }

    @DeleteMapping
    @PreAuthorize("@perm.can(authentication, 'COURSE_MGMT_CERTIFICATE', 'delete')")
    @Operation(summary = "Remove the course's own certificate setup (the course uses the organization design again)")
    public ResponseEntity<ApiResponse<CourseCertificateDto.Response>> reset(@PathVariable Long courseId) {
        return ResponseEntity.ok(ApiResponse.success("Course certificate removed. The organization design is used again.", service.reset(courseId)));
    }
}