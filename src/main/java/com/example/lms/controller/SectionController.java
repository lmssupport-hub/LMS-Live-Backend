package com.example.lms.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import com.example.lms.dto.SectionDto;
import com.example.lms.service.SectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/courses/{courseId}/sections")
@SecurityRequirement(name = "bearerAuth")
public class SectionController {

    private final SectionService sectionService;

    public SectionController(SectionService sectionService) {
        this.sectionService = sectionService;
    }

    @PostMapping
    @PreAuthorize("@perm.can(authentication, 'COURSE_MGMT_ORGANIZE_MODULES', 'create')")
    public ResponseEntity<SectionDto.ApiResponse<SectionDto.SectionResponse>> createSection(
            @PathVariable Long courseId,
            @Valid @RequestBody SectionDto.SectionRequest request) {
        SectionDto.SectionResponse created = sectionService.createSection(courseId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(SectionDto.ApiResponse.success("Section created successfully.", created));
    }

    // Reads stay open to every authenticated user.
    @GetMapping
    public ResponseEntity<SectionDto.ApiResponse<List<SectionDto.SectionResponse>>> getAllSections(
            @PathVariable Long courseId,
            @RequestParam(defaultValue = "false") boolean withSubSections) {
        List<SectionDto.SectionResponse> sections = sectionService.getAllSections(courseId, withSubSections);
        return ResponseEntity.ok(SectionDto.ApiResponse.success("Sections fetched successfully.", sections));
    }

    @GetMapping("/{sectionId}")
    public ResponseEntity<SectionDto.ApiResponse<SectionDto.SectionResponse>> getSectionById(
            @PathVariable Long courseId,
            @PathVariable Long sectionId) {
        SectionDto.SectionResponse section = sectionService.getSectionById(courseId, sectionId);
        return ResponseEntity.ok(SectionDto.ApiResponse.success("Section fetched successfully.", section));
    }

    @PutMapping("/{sectionId}")
    @PreAuthorize("@perm.can(authentication, 'COURSE_MGMT_ORGANIZE_MODULES', 'update')")
    public ResponseEntity<SectionDto.ApiResponse<SectionDto.SectionResponse>> updateSection(
            @PathVariable Long courseId,
            @PathVariable Long sectionId,
            @Valid @RequestBody SectionDto.SectionRequest request) {
        SectionDto.SectionResponse updated = sectionService.updateSection(courseId, sectionId, request);
        return ResponseEntity.ok(SectionDto.ApiResponse.success("Section updated successfully.", updated));
    }

    @DeleteMapping("/{sectionId}")
    @PreAuthorize("@perm.can(authentication, 'COURSE_MGMT_ORGANIZE_MODULES', 'delete')")
    public ResponseEntity<SectionDto.ApiResponse<Void>> deleteSection(
            @PathVariable Long courseId,
            @PathVariable Long sectionId) {
        sectionService.deleteSection(courseId, sectionId);
        return ResponseEntity.ok(SectionDto.ApiResponse.success("Section deleted successfully."));
    }

    @PatchMapping("/reorder")
    @PreAuthorize("@perm.can(authentication, 'COURSE_MGMT_ORGANIZE_MODULES', 'update')")
    public ResponseEntity<SectionDto.ApiResponse<List<SectionDto.SectionResponse>>> reorderSections(
            @PathVariable Long courseId,
            @Valid @RequestBody SectionDto.ReorderRequest request) {
        List<SectionDto.SectionResponse> reordered = sectionService.reorderSections(courseId, request);
        return ResponseEntity.ok(SectionDto.ApiResponse.success("Sections reordered successfully.", reordered));
    }
}