package com.example.lms.service;

import com.example.lms.dto.SignUpDto;
import com.example.lms.entity.User;
import com.example.lms.exception.ApiException;
import com.example.lms.repository.UserRepository;
import com.example.lms.util.CommonPasswordChecker;
import com.example.lms.util.PhoneValidationUtil;
import com.example.lms.util.SearchInput;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class SignUpService {
    /** Fields the admin list may be sorted by (anything else in ?sort= is ignored). */
    private static final Set<String> ADMIN_SORT_FIELDS = Set.of("id", "createdAt", "firstName", "lastName", "email", "active");

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PackageService packageService;
    private final PasswordResetEmailService emailService;

    @Transactional
    public SignUpDto.SignUpResponse signUp(SignUpDto.SignUpRequest request) {
        try {
            validate(request);
            User saved = createAdmin(request);

            // Free + "Auto-assign on signup" + Active package irundha, new admin-ku assign pannum.
            packageService.assignAutoPackageOnSignup(saved);

            sendWelcomeMailAfterCommit(saved);
            return toResponse(saved);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException("Unable to create an account. Please try again later.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    /**
     * Website "Buy Plan": the account is created only together with a successful payment.
     * One transaction - a failed payment leaves no user behind. The free package is not assigned.
     */
    @Transactional
    public SignUpDto.SignUpResponse signUpWithPlan(SignUpDto.PaidSignUpRequest request) {
        validate(request.getSignup());
        User saved = createAdmin(request.getSignup());
        packageService.purchaseForNewAdmin(saved, request.getPayment());
        sendWelcomeMailAfterCommit(saved);
        return toResponse(saved);
    }

    /**
     * "Sign-up completed" mail. Sent only after the transaction commits (a failed payment rolls the user back,
     * and then nobody should be welcomed), on its own thread so a slow mail server never delays the response,
     * and a failure is only logged - the account already exists.
     */
    private void sendWelcomeMailAfterCommit(User user) {
        String email = user.getEmail();
        String name = user.getFirstName();
        Runnable send = () -> CompletableFuture.runAsync(() -> {
            try {
                emailService.sendSignupWelcomeEmail(email, name);
            } catch (RuntimeException e) {
                log.warn("Welcome mail was not sent for user {}: {}", user.getId(), e.getMessage());
            }
        });
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    /** Every signup rule, without creating anything. */
    public void validate(SignUpDto.SignUpRequest request) {
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new ApiException("Passwords do not match.", HttpStatus.BAD_REQUEST);
        }
        if (request.getPassword().equalsIgnoreCase(request.getEmail())) {
            throw new ApiException("Password should not match Email ID.", HttpStatus.BAD_REQUEST);
        }
        if (CommonPasswordChecker.isCommon(request.getPassword())) {
            throw new ApiException("Password should not be a commonly used password.", HttpStatus.BAD_REQUEST);
        }
        if (!PhoneValidationUtil.isSupportedCountryCode(request.getCountryCode())) {
            throw new ApiException("Country Code is required", HttpStatus.BAD_REQUEST);
        }
        if (!PhoneValidationUtil.isValid(request.getCountryCode(), request.getPhoneNumber())) {
            throw new ApiException(
                    "Enter a phone number with a valid length for the selected country code.",
                    HttpStatus.BAD_REQUEST);
        }
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new ApiException("Email ID already exists.", HttpStatus.CONFLICT);
        }
    }

    private User createAdmin(SignUpDto.SignUpRequest request) {
        User user = User.builder()
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .email(request.getEmail())
                .countryCode(request.getCountryCode())
                .phoneNumber(request.getPhoneNumber())
                .password(passwordEncoder.encode(request.getPassword()))
                .role("ADMIN")
                .acceptedTerms(request.getAcceptTerms())
                .active(true)
                .build();
        try {
            return userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            throw new ApiException("Email ID already exists.", HttpStatus.CONFLICT);
        }
    }

    private SignUpDto.SignUpResponse toResponse(User saved) {
        return SignUpDto.SignUpResponse.builder()
                .id(saved.getId())
                .firstName(saved.getFirstName())
                .lastName(saved.getLastName())
                .email(saved.getEmail())
                .countryCode(saved.getCountryCode())
                .phoneNumber(saved.getPhoneNumber())
                .role(saved.getRole())
                .build();
    }

    /** Backs GET /api/auth/signup/admins — User-table fields only, no package join. */
    public Page<SignUpDto.AdminSummary> listAdmins(String search, String status, Pageable pageable) {
        Boolean active = switch (status == null ? "All" : status) {
            case "Active" -> Boolean.TRUE;
            case "Inactive" -> Boolean.FALSE;
            default -> null;
        };
        // search: wildcards escaped; sort: only whitelisted fields (a client can not sort by "password" etc.)
        String term = (search == null || search.isBlank()) ? null : SearchInput.escapeLike(search);
        Pageable safe = SearchInput.safePageable(pageable, ADMIN_SORT_FIELDS, Sort.by(Sort.Direction.DESC, "createdAt"));
        return userRepository.findAdmins(term, active, safe).map(this::toAdminSummary);
    }

    private SignUpDto.AdminSummary toAdminSummary(User u) {
        return SignUpDto.AdminSummary.builder()
                .id(u.getId())
                .username((u.getFirstName() + " " + u.getLastName()).trim())
                .email(u.getEmail())
                .role(u.getRole())
                .status(Boolean.TRUE.equals(u.getActive()) ? "Active" : "Inactive")
                .packageId(u.getPackageId())
                .packageExpiresAt(u.getPackageExpiresAt())
                .createdAt(u.getCreatedAt())
                .build();
    }
}