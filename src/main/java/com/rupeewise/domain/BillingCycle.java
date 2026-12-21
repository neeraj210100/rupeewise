package com.rupeewise.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

public enum BillingCycle {
    WEEKLY, MONTHLY, QUARTERLY, YEARLY;

    /** Cost of one billing cycle expressed per month. */
    public BigDecimal toMonthly(BigDecimal amount) {
        return switch (this) {
            case WEEKLY -> amount.multiply(BigDecimal.valueOf(52)).divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
            case MONTHLY -> amount.setScale(2, RoundingMode.HALF_UP);
            case QUARTERLY -> amount.divide(BigDecimal.valueOf(3), 2, RoundingMode.HALF_UP);
            case YEARLY -> amount.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
        };
    }

    public LocalDate advance(LocalDate date) {
        return switch (this) {
            case WEEKLY -> date.plusWeeks(1);
            case MONTHLY -> date.plusMonths(1);
            case QUARTERLY -> date.plusMonths(3);
            case YEARLY -> date.plusYears(1);
        };
    }
}
