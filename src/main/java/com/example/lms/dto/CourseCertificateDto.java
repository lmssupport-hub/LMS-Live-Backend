package com.example.lms.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * API shape of a course's certificate setup. The request is the same body as the organization design
 * (CertificateTemplateDto.SaveRequest, including the validity), so the same designer screen saves both.
 */
public class CourseCertificateDto {

    /**
     * What the Certificate screen of a course opens with.
     *
     * custom = true: this course has its own saved setup.
     * custom = false: nothing saved for this course; template is the organization design (or null when the admin
     * never saved one either, and the screen then shows its blank default design).
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Response {
        private Long courseId;
        private String courseName;
        private boolean custom;
        private CertificateTemplateDto.Response template;
    }
}