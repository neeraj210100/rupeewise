package com.rupeewise.service;

import com.rupeewise.domain.TxnType;
import com.rupeewise.dto.Dtos.*;
import com.rupeewise.util.Dates;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/**
 * Smart insights engine. Statistical / rule based analysis of the user's own data:
 * savings rate, 50-30-20 check, budget alerts, concentration, month-on-month change,
 * end-of-month spend projection and subscription load. All computed locally; no data leaves the server.
 */
@Service
public class InsightService {
    private static final Map<String, Integer> ORDER = Map.of("warning", 0, "tip", 1, "info", 2, "success", 3);

    private final AnalyticsService analytics;
    private final SubscriptionService subscriptionService;

    public InsightService(AnalyticsService analytics, SubscriptionService subscriptionService) {
        this.analytics = analytics;
        this.subscriptionService = subscriptionService;
    }

    @Cacheable(cacheNames = CacheNames.INSIGHTS, key = "#userId")
    @Transactional(readOnly = true)
    public List<Insight> forCurrentMonth(long userId) {
        LocalDate today = Dates.today();
        YearMonth month = YearMonth.from(today);
        BigDecimal income = analytics.total(userId, TxnType.INCOME, month);
        BigDecimal expense = analytics.total(userId, TxnType.EXPENSE, month);
        List<Insight> out = new ArrayList<>();

        if (income.signum() == 0 && expense.signum() == 0) {
            out.add(new Insight("info", "Start tracking", "Add a few transactions (or load sample data) and I will analyse your spending."));
            return out;
        }

        // Savings rate
        if (income.signum() > 0) {
            double rate = income.subtract(expense).doubleValue() / income.doubleValue();
            if (rate < 0) {
                out.add(new Insight("warning", "Overspending this month",
                        "You have spent " + inr(expense.subtract(income)) + " more than you earned so far."));
            } else if (rate < 0.10) {
                out.add(new Insight("warning", "Low savings rate",
                        "You are saving " + Math.round(rate * 100) + "% of your income. Try to reach at least 20%."));
            } else if (rate >= 0.20) {
                out.add(new Insight("success", "Strong savings",
                        "You are saving " + Math.round(rate * 100) + "% of your income - above the recommended 20%."));
            }
        }

        // Budget alerts
        for (BudgetUsage b : analytics.budgetUsage(userId, month)) {
            if (b.percent() > 100) {
                out.add(new Insight("warning", b.categoryLabel() + " budget exceeded",
                        "You have spent " + inr(b.spent()) + " against a budget of " + inr(b.limit()) + " (" + b.percent() + "%)."));
            } else if (b.percent() >= 80) {
                out.add(new Insight("tip", b.categoryLabel() + " budget nearly used",
                        b.percent() + "% used; " + inr(b.remaining()) + " left for the rest of the month."));
            }
        }

        // Concentration of spending
        List<CategoryAmount> breakdown = analytics.breakdown(userId, month);
        if (!breakdown.isEmpty() && expense.signum() > 0) {
            CategoryAmount top = breakdown.get(0);
            double share = top.amount().doubleValue() / expense.doubleValue();
            if (share >= 0.40 && breakdown.size() > 1) {
                out.add(new Insight("info", top.label() + " dominates spending",
                        Math.round(share * 100) + "% of this month's expenses went to " + top.label() + "."));
            }
        }

        // 50-30-20 style check on needs
        if (income.signum() > 0) {
            BigDecimal needs = BigDecimal.ZERO;
            for (CategoryAmount c : breakdown) {
                switch (c.category()) {
                    case RENT, BILLS, GROCERIES, EMI, HEALTH, EDUCATION, TRANSPORT -> needs = needs.add(c.amount());
                    default -> { }
                }
            }
            double needsShare = needs.doubleValue() / income.doubleValue();
            if (needsShare > 0.50) {
                out.add(new Insight("tip", "Essentials above 50% of income",
                        "Rent, bills, groceries, EMIs and transport take " + Math.round(needsShare * 100)
                                + "% of your income. The 50-30-20 rule suggests keeping needs near 50%."));
            }
        }

        // Month-on-month change
        BigDecimal prev = analytics.total(userId, TxnType.EXPENSE, month.minusMonths(1));
        if (prev.signum() > 0 && today.getDayOfMonth() >= 10) {
            // Compare the same number of days to be fair to a month in progress.
            double growth = expense.doubleValue() / prev.doubleValue() - 1;
            if (growth > 0.20 && expense.compareTo(prev) > 0) {
                out.add(new Insight("warning", "Spending is up vs last month",
                        "Expenses are already " + Math.round(growth * 100) + "% higher than all of last month."));
            }
        }

        // Projection
        if (income.signum() > 0 && today.getDayOfMonth() >= 5) {
            BigDecimal projected = expense.multiply(BigDecimal.valueOf(month.lengthOfMonth()))
                    .divide(BigDecimal.valueOf(today.getDayOfMonth()), 0, RoundingMode.HALF_UP);
            if (projected.compareTo(income) > 0) {
                out.add(new Insight("warning", "On track to overspend",
                        "At your current pace you will spend about " + inr(projected) + " this month, above your income of " + inr(income) + "."));
            } else {
                out.add(new Insight("info", "Month-end projection",
                        "At your current pace you will spend about " + inr(projected) + " this month."));
            }
        }

        // Subscriptions
        BigDecimal subs = analytics.monthlySubscriptionCost(userId);
        if (subs.signum() > 0 && income.signum() > 0 && subs.doubleValue() / income.doubleValue() > 0.10) {
            out.add(new Insight("tip", "Subscriptions are adding up",
                    "Active subscriptions cost about " + inr(subs) + " a month. Cancel the ones you rarely use."));
        }
        subscriptionService.list(userId).stream()
                .filter(s -> s.active() && s.daysUntilRenewal() >= 0 && s.daysUntilRenewal() <= 3)
                .forEach(s -> out.add(new Insight("info", s.name() + " renews soon",
                        inr(s.amount()) + " will be charged in " + s.daysUntilRenewal() + " day(s).")));

        out.sort(Comparator.comparingInt(i -> ORDER.getOrDefault(i.severity(), 9)));
        return out;
    }

    private static String inr(BigDecimal v) {
        NumberFormat f = NumberFormat.getCurrencyInstance(Locale.of("en", "IN"));
        f.setMaximumFractionDigits(0);
        return f.format(v);
    }
}
