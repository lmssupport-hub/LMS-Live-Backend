package com.example.lms.controller;

import com.example.lms.config.AuthPrincipal;
import com.example.lms.dto.OnlineBankingDto;
import com.example.lms.dto.PackageDto;
import com.example.lms.service.OnlineBankingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments/online-banking")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class OnlineBankingController {

    private final OnlineBankingService onlineBanking;

    @GetMapping("/banks")
    public List<OnlineBankingDto.Bank> banks(@RequestParam(required = false) String search) {
        return onlineBanking.banks(search);
    }

    @PostMapping("/login")
    public OnlineBankingDto.Challenge login(@Valid @RequestBody OnlineBankingDto.LoginRequest request,
                                            Authentication authentication) {
        return onlineBanking.login(userIdOf(authentication), request);
    }

    @PostMapping("/resend-otp")
    public OnlineBankingDto.Challenge resendOtp(@Valid @RequestBody OnlineBankingDto.ResendRequest request,
                                                Authentication authentication) {
        return onlineBanking.resendOtp(userIdOf(authentication), request.getChallengeId());
    }

    @PostMapping("/verify-otp")
    public PackageDto.MySubscription verifyOtp(@Valid @RequestBody OnlineBankingDto.VerifyRequest request,
                                               Authentication authentication) {
        return onlineBanking.verifyOtp(userIdOf(authentication), request);
    }

    private static Long userIdOf(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof AuthPrincipal principal) {
            return principal.getId();
        }
        return null;
    }
}