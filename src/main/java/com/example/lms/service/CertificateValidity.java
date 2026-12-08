package com.example.lms.service;

import com.example.lms.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/**
 * How long a certificate stays valid, counted from the day it is issued.
 *
 * A validity is a pair (value, unit): "6 MONTHS", "30 DAYS", "2 YEARS". Both null = the certificate never expires.
 * Pure rules, no Spring or database access, so it can be unit tested on its own.
 */
public final class CertificateValidity {

    public static final String DAYS = "DAYS";
    public static final String MONTHS = "MONTHS";
    public static final String YEARS = "YEARS";

    private static final Set<String> UNITS = Set.of(DAYS, MONTHS, YEARS);
    private static final int MAX_VALUE = 999;

    private CertificateValidity() {
    }

    /** The moment the certificate expires, or null when it has no validity (never expires). */
    public static LocalDateTime expiryOf(LocalDateTime issuedAt, Integer value, String unit) {
        if (issuedAt == null || value == null || unit == null) {
            return null;
        }
        return switch (unit) {
            case DAYS -> issuedAt.plusDays(value);
            case MONTHS -> issuedAt.plusMonths(value);
            case YEARS -> issuedAt.plusYears(value);
            default -> null;
        };
    }

    /** True when the certificate has an expiry and it has already passed. */
    public static boolean isExpired(LocalDateTime expiresAt, LocalDateTime now) {
        return expiresAt != null && now.isAfter(expiresAt);
    }

    /** "Expiring soon" starts this many calendar days before the expiry date. */
    public static final int EXPIRING_SOON_DAYS = 3;

    public enum Status { ACTIVE, EXPIRING_SOON, EXPIRED, OVERDUE }

    /**
     * daysLeft: calendar days until the expiry date (0 = expires today or already expired), null = never expires.
     * overdueDays: calendar days past the expiry date, 0 unless OVERDUE.
     */
    public record State(Status status, Long daysLeft, long overdueDays) {
    }

    /** EXPIRED = the expiry passed today; OVERDUE = it passed on an earlier date. */
    public static State stateOf(LocalDateTime expiresAt, LocalDateTime now) {
        if (expiresAt == null) {
            return new State(Status.ACTIVE, null, 0);
        }
        long days = ChronoUnit.DAYS.between(now.toLocalDate(), expiresAt.toLocalDate());
        if (isExpired(expiresAt, now)) {
            long overdue = -days;
            return new State(overdue > 0 ? Status.OVERDUE : Status.EXPIRED, 0L, overdue);
        }
        return new State(days <= EXPIRING_SOON_DAYS ? Status.EXPIRING_SOON : Status.ACTIVE, days, 0);
    }

    /** value and unit must be given together (or both left empty = never expires). */
    public static void validate(Integer value, String unit) {
        if (value == null && unit == null) {
            return;
        }
        if (value == null || unit == null) {
            throw new ApiException("Enter both the validity number and its unit (days, months or years).", HttpStatus.BAD_REQUEST);
        }
        if (!UNITS.contains(unit)) {
            throw new ApiException("Validity unit must be days, months or years.", HttpStatus.BAD_REQUEST);
        }
        if (value < 1 || value > MAX_VALUE) {
            throw new ApiException("Validity must be between 1 and " + MAX_VALUE + ".", HttpStatus.BAD_REQUEST);
        }
    }
}