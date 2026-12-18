package com.example.lms.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Amount text as the learner sees it in the app: "$14", "$14.50". */
public final class MoneyText {

    private MoneyText() {
    }

    /** null for a missing or zero amount. */
    public static String dollars(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            return null;
        }
        BigDecimal trimmed = amount.stripTrailingZeros();
        return "$" + (trimmed.scale() <= 0
                ? trimmed.toPlainString()
                : amount.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }
}