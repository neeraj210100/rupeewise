package com.rupeewise.service;

import com.rupeewise.domain.Budget;
import com.rupeewise.domain.Category;
import com.rupeewise.domain.Subscription;
import com.rupeewise.domain.TxnType;
import com.rupeewise.dto.Dtos.*;
import com.rupeewise.repo.BudgetRepository;
import com.rupeewise.repo.SubscriptionRepository;
import com.rupeewise.repo.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.*;

/** Pure computation over a user's data: totals, breakdowns, trends, budget usage and the financial health score. */
@Service
@Transactional(readOnly = true)
public class AnalyticsService {
    private final TransactionRepository txns;
    private final BudgetRepository budgets;
    private final SubscriptionRepository subscriptions;

    public AnalyticsService(TransactionRepository txns, BudgetRepository budgets, SubscriptionRepository subscriptions) {
        this.txns = txns;
        this.budgets = budgets;
        this.subscriptions = subscriptions;
    }

    public BigDecimal total(long userId, TxnType type, YearMonth month) {
        BigDecimal v = txns.sumAmount(userId, type, month.atDay(1), month.atEndOfMonth());
        return v == null ? BigDecimal.ZERO : v;
    }

    public List<CategoryAmount> breakdown(long userId, YearMonth month) {
        List<CategoryAmount> out = new ArrayList<>();
        for (Object[] row : txns.expenseByCategory(userId, month.atDay(1), month.atEndOfMonth())) {
            Category c = (Category) row[0];
            out.add(new CategoryAmount(c, c.label(), (BigDecimal) row[1]));
        }
        return out;
    }

    /** Income and expense for the {@code months} months ending at {@code end}, oldest first. */
    public List<MonthPoint> trend(long userId, YearMonth end, int months) {
        List<MonthPoint> out = new ArrayList<>();
        for (int i = months - 1; i >= 0; i--) {
            YearMonth m = end.minusMonths(i);
            out.add(new MonthPoint(m.toString(), total(userId, TxnType.INCOME, m), total(userId, TxnType.EXPENSE, m)));
        }
        return out;
    }

    public List<BudgetUsage> budgetUsage(long userId, YearMonth month) {
        Map<Category, BigDecimal> spent = new HashMap<>();
        breakdown(userId, month).forEach(c -> spent.put(c.category(), c.amount()));
        List<BudgetUsage> out = new ArrayList<>();
        for (Budget b : budgets.findByUserId(userId)) {
            BigDecimal s = spent.getOrDefault(b.getCategory(), BigDecimal.ZERO);
            int percent = s.multiply(BigDecimal.valueOf(100)).divide(b.getMonthlyLimit(), 0, RoundingMode.HALF_UP).intValue();
            out.add(new BudgetUsage(b.getId(), b.getCategory(), b.getCategory().label(), b.getMonthlyLimit(), s,
                    b.getMonthlyLimit().subtract(s), percent));
        }
        out.sort(Comparator.comparingInt(BudgetUsage::percent).reversed());
        return out;
    }

    public BigDecimal monthlySubscriptionCost(long userId) {
        return subscriptions.findByUserIdOrderByIdAsc(userId).stream()
                .filter(Subscription::isActive)
                .map(s -> s.getBillingCycle().toMonthly(s.getAmount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Financial health score out of 100:
     * savings rate (40) + budget discipline (30) + subscription load (15) + spending trend (15).
     */
    public HealthScore health(long userId, YearMonth month, BigDecimal income, BigDecimal expense,
                              List<BudgetUsage> usage, BigDecimal subscriptionCost) {
        if (income.signum() == 0 && expense.signum() == 0) {
            return new HealthScore(0, "No data yet", List.of());
        }
        List<Factor> factors = new ArrayList<>();

        // 1. Savings rate: 20%+ earns full marks.
        int savingsPts = 0;
        String savingsTip = "Add your income to see your savings rate.";
        if (income.signum() > 0) {
            double rate = income.subtract(expense).doubleValue() / income.doubleValue();
            savingsPts = (int) Math.round(clamp(rate / 0.20) * 40);
            savingsTip = rate >= 0.20 ? "Great - you are saving 20% or more of your income."
                    : rate >= 0 ? "Aim to save at least 20% of your income each month."
                    : "You spent more than you earned this month.";
        }
        factors.add(new Factor("Savings rate", savingsPts, 40, savingsTip));

        // 2. Budget discipline: share of budgets that are within limit.
        int budgetPts;
        String budgetTip;
        if (usage.isEmpty()) {
            budgetPts = 15;
            budgetTip = "Set category budgets to earn the full 30 points.";
        } else {
            long within = usage.stream().filter(u -> u.percent() <= 100).count();
            budgetPts = (int) Math.round(30.0 * within / usage.size());
            budgetTip = within == usage.size() ? "All budgets are on track." : (usage.size() - within) + " budget(s) exceeded.";
        }
        factors.add(new Factor("Budget discipline", budgetPts, 30, budgetTip));

        // 3. Subscription load: <=5% of income is full marks, >=15% is zero.
        int subPts = 0;
        String subTip = "Add your income to evaluate subscription load.";
        if (income.signum() > 0) {
            double share = subscriptionCost.doubleValue() / income.doubleValue();
            subPts = (int) Math.round(clamp((0.15 - share) / 0.10) * 15);
            subTip = share <= 0.05 ? "Subscriptions are a small part of your income."
                    : "Subscriptions take " + Math.round(share * 100) + "% of your income; review unused ones.";
        }
        factors.add(new Factor("Subscription load", subPts, 15, subTip));

        // 4. Spending trend vs previous month: flat or lower is full marks, +30% is zero.
        BigDecimal prev = total(userId, TxnType.EXPENSE, month.minusMonths(1));
        int trendPts = 10;
        String trendTip = "Not enough history to compare with last month yet.";
        if (prev.signum() > 0) {
            double growth = expense.doubleValue() / prev.doubleValue() - 1;
            trendPts = (int) Math.round(clamp((0.30 - growth) / 0.30) * 15);
            trendTip = growth <= 0 ? "Spending is lower than or equal to last month."
                    : "Spending is up " + Math.round(growth * 100) + "% from last month.";
        }
        factors.add(new Factor("Spending trend", trendPts, 15, trendTip));

        int score = factors.stream().mapToInt(Factor::points).sum();
        String label = score >= 80 ? "Excellent" : score >= 60 ? "Good" : score >= 40 ? "Fair" : "Needs attention";
        return new HealthScore(score, label, factors);
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }
}
