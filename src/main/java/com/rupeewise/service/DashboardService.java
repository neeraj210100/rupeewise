package com.rupeewise.service;

import com.rupeewise.domain.TxnType;
import com.rupeewise.dto.Dtos.*;
import com.rupeewise.repo.TransactionRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;

@Service
public class DashboardService {
    private final AnalyticsService analytics;
    private final TransactionRepository txns;

    public DashboardService(AnalyticsService analytics, TransactionRepository txns) {
        this.analytics = analytics;
        this.txns = txns;
    }

    /** Cached in Redis (10 min TTL). Any write by the user evicts the cache, see the @CacheEvict methods. */
    @Cacheable(cacheNames = CacheNames.DASHBOARD, key = "#userId + ':' + #month")
    @Transactional(readOnly = true)
    public DashboardSummary summary(long userId, YearMonth month) {
        BigDecimal income = analytics.total(userId, TxnType.INCOME, month);
        BigDecimal expense = analytics.total(userId, TxnType.EXPENSE, month);
        BigDecimal savings = income.subtract(expense);
        int rate = income.signum() == 0 ? 0
                : savings.multiply(BigDecimal.valueOf(100)).divide(income, 0, RoundingMode.HALF_UP).intValue();
        List<BudgetUsage> usage = analytics.budgetUsage(userId, month);
        BigDecimal subs = analytics.monthlySubscriptionCost(userId);
        List<TxnResponse> recent = txns.findByUserIdAndTxnDateBetweenOrderByTxnDateDescIdDesc(userId, month.atDay(1), month.atEndOfMonth())
                .stream().limit(6).map(TransactionService::toDto).toList();

        return new DashboardSummary(month.toString(), income, expense, savings, rate, subs,
                analytics.health(userId, month, income, expense, usage, subs),
                analytics.breakdown(userId, month), analytics.trend(userId, month, 6), usage, recent);
    }
}
