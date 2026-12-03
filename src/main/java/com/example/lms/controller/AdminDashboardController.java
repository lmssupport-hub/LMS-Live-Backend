package com.example.lms.controller;

import com.example.lms.dto.AdminDashboardDto;
import com.example.lms.dto.ApiResponse;
import com.example.lms.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Admin dashboard home. Every logged-in non-learner sees the numbers of their own organization. */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class AdminDashboardController {

    private final AdminDashboardService dashboardService;

    /**
     * GET /api/dashboard/admin?from=2025-01-01&to=2025-03-31 - the three charts cover exactly these dates
     * (daily / weekly / monthly buckets, depending on the length of the range).
     * Without from/to the legacy ?period=WEEK|MONTH|YEAR (default MONTH) is used.
     */
    @GetMapping("/admin")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<AdminDashboardDto.Response>> adminDashboard(
            @RequestParam(defaultValue = "MONTH") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ApiResponse.success(
                "Dashboard fetched successfully.", dashboardService.getDashboard(period, from, to)));
    }
}