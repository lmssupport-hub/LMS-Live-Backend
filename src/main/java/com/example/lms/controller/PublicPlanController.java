package com.example.lms.controller;

import com.example.lms.dto.PackageDto;
import com.example.lms.service.PackageService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Public website "Plans" page: read-only, no login needed. */
@RestController
@RequestMapping("/api/public/plans")
public class PublicPlanController {
    private final PackageService packageService;

    public PublicPlanController(PackageService packageService) {
        this.packageService = packageService;
    }

    @GetMapping
    public List<PackageDto.Response> list() {
        return packageService.getPublicPlans();
    }
}
