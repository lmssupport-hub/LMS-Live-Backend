package com.example.lms.service;

import com.example.lms.dto.OnlineBankingDto;
import com.example.lms.dto.PackageDto;
import com.example.lms.exception.ApiException;
import com.example.lms.exception.RateLimitExceededException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TEST-MODE online banking: bank -> login -> OTP -> package. No bank is contacted.
 * Sessions are kept in memory (single server instance); a restart just asks the user to log in again.
 */
@Service
@RequiredArgsConstructor
public class OnlineBankingService {

    static final Duration SESSION_LIFETIME = Duration.ofMinutes(5);
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(30);
    static final Duration FAILED_LOGIN_WINDOW = Duration.ofMinutes(10);
    static final int MAX_FAILED_LOGINS = 5;
    static final int MAX_OTP_ATTEMPTS = 5;
    private static final String TEST_OTP = "111111";
    private static final String SESSION_OVER = "Your bank session has expired. Please log in again.";

    private static final List<OnlineBankingDto.Bank> BANKS = List.of(
            bank("SBI", "State Bank of India", "SBI", true),
            bank("HDFC", "HDFC Bank", "HDFC", true),
            bank("ICICI", "ICICI Bank", "ICICI", true),
            bank("AXIS", "Axis Bank", "Axis", true),
            bank("KOTAK", "Kotak Mahindra Bank", "Kotak", true),
            bank("PNB", "Punjab National Bank", "PNB", true),
            bank("BOB", "Bank of Baroda", "BoB", true),
            bank("CANARA", "Canara Bank", "Canara", true),
            bank("UNION", "Union Bank of India", "Union", true),
            bank("INDIAN", "Indian Bank", "Indian Bank", false),
            bank("IDFC", "IDFC FIRST Bank", "IDFC FIRST", false),
            bank("YES", "Yes Bank", "Yes Bank", false),
            bank("INDUSIND", "IndusInd Bank", "IndusInd", false));

    private final PackageService packageService;

    @Value("${payment.test-mode:false}")
    private boolean testMode;
    @Value("${payment.online-banking.test-user-id:testuser}")
    private String testUserId;
    @Value("${payment.online-banking.test-password:test123}")
    private String testPassword;

    /** One open session per user: a new login replaces the previous one. */
    private final ConcurrentHashMap<Long, Session> sessions = new ConcurrentHashMap<>();
    /** userId -> {failure count, window start} */
    private final ConcurrentHashMap<Long, long[]> failedLogins = new ConcurrentHashMap<>();

    private static final class Session {
        final String id = UUID.randomUUID().toString();
        final Long packageId;
        long expiresAt;
        long resendAt;
        int wrongOtps;

        Session(Long packageId) {
            this.packageId = packageId;
        }
    }

    public List<OnlineBankingDto.Bank> banks(String search) {
        String query = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        if (query.length() > 100) {
            throw new ApiException("Search text cannot exceed 100 characters.", HttpStatus.BAD_REQUEST);
        }
        return BANKS.stream()
                .filter(b -> b.name().toLowerCase(Locale.ROOT).contains(query)
                        || b.shortName().toLowerCase(Locale.ROOT).contains(query))
                .toList();
    }

    public OnlineBankingDto.Challenge login(Long userId, OnlineBankingDto.LoginRequest request) {
        requireTestMode();
        packageService.requirePurchasable(userId, request.getPackageId());
        if (BANKS.stream().noneMatch(b -> b.code().equals(request.getBankCode()))) {
            throw new ApiException("Please select your bank", HttpStatus.BAD_REQUEST);
        }

        long now = now();
        long[] failures = failedLogins.compute(userId, (k, v) ->
                v == null || now - v[1] > FAILED_LOGIN_WINDOW.toMillis() ? new long[]{0, now} : v);
        synchronized (failures) {
            if (failures[0] >= MAX_FAILED_LOGINS) {
                throw new RateLimitExceededException("Too many failed login attempts. Please try again later.");
            }
            boolean ok = same(request.getUserId().trim(), testUserId) & same(request.getPassword(), testPassword);
            if (!ok) {
                failures[0]++;
                // 400, not 401: a 401 would log the user out of the LMS.
                throw new ApiException("Invalid User ID or password.", HttpStatus.BAD_REQUEST);
            }
        }
        failedLogins.remove(userId);

        Session session = new Session(request.getPackageId());
        session.expiresAt = now + SESSION_LIFETIME.toMillis();
        session.resendAt = now + RESEND_COOLDOWN.toMillis();
        sessions.put(userId, session);
        return challenge(session);
    }

    public OnlineBankingDto.Challenge resendOtp(Long userId, String challengeId) {
        requireTestMode();
        Session session = requireSession(userId, challengeId);
        synchronized (session) {
            long now = now();
            if (now < session.resendAt) {
                throw new RateLimitExceededException("Please wait before requesting a new OTP.");
            }
            session.expiresAt = now + SESSION_LIFETIME.toMillis();
            session.resendAt = now + RESEND_COOLDOWN.toMillis();
            return challenge(session);
        }
    }

    public PackageDto.MySubscription verifyOtp(Long userId, OnlineBankingDto.VerifyRequest request) {
        requireTestMode();
        Session session = requireSession(userId, request.getChallengeId());
        synchronized (session) {
            if (!same(request.getOtp(), TEST_OTP)) {
                if (++session.wrongOtps >= MAX_OTP_ATTEMPTS) {
                    sessions.remove(userId, session);
                    throw new ApiException("Too many wrong OTPs. Please log in again.", HttpStatus.GONE);
                }
                throw new ApiException("Invalid OTP.", HttpStatus.BAD_REQUEST);
            }
            // Consume first: two parallel "Verify" requests can only buy once.
            if (!sessions.remove(userId, session)) {
                throw new ApiException(SESSION_OVER, HttpStatus.GONE);
            }
        }
        return packageService.completeVerifiedPurchase(userId, session.packageId, request.getBilling());
    }

    private Session requireSession(Long userId, String challengeId) {
        if (userId == null) {
            throw new ApiException("Authentication is required to access this resource.", HttpStatus.UNAUTHORIZED);
        }
        Session session = sessions.get(userId);
        if (session == null || !session.id.equals(challengeId) || now() >= session.expiresAt) {
            throw new ApiException(SESSION_OVER, HttpStatus.GONE);
        }
        return session;
    }

    private void requireTestMode() {
        if (!testMode) {
            throw new ApiException("Online payment is not available right now.", HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private OnlineBankingDto.Challenge challenge(Session session) {
        return new OnlineBankingDto.Challenge(session.id, SESSION_LIFETIME.toSeconds(), RESEND_COOLDOWN.toSeconds());
    }

    long now() {
        return System.currentTimeMillis();
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static OnlineBankingDto.Bank bank(String code, String name, String shortName, boolean featured) {
        return new OnlineBankingDto.Bank(code, name, shortName, featured);
    }
}