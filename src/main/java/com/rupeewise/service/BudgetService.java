package com.rupeewise.service;

import com.rupeewise.domain.Budget;
import com.rupeewise.dto.Dtos.BudgetRequest;
import com.rupeewise.dto.Dtos.BudgetUsage;
import com.rupeewise.repo.BudgetRepository;
import com.rupeewise.web.NotFoundException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;

@Service
public class BudgetService {
    private final BudgetRepository repo;
    private final AnalyticsService analytics;

    public BudgetService(BudgetRepository repo, AnalyticsService analytics) {
        this.repo = repo;
        this.analytics = analytics;
    }

    @Transactional(readOnly = true)
    public List<BudgetUsage> usage(long userId, YearMonth month) {
        return analytics.budgetUsage(userId, month);
    }

    /** One budget per category: creating again for the same category updates the limit. */
    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public void upsert(long userId, BudgetRequest r) {
        if (r.category().isIncome()) throw new IllegalArgumentException("Budgets apply to expense categories only");
        Budget b = repo.findByUserIdAndCategory(userId, r.category())
                .orElseGet(() -> new Budget(userId, r.category(), r.monthlyLimit()));
        b.setMonthlyLimit(r.monthlyLimit());
        repo.save(b);
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public void delete(long userId, long id) {
        repo.delete(repo.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Budget")));
    }
}
