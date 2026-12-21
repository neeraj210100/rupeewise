package com.rupeewise.service;

import com.rupeewise.domain.Subscription;
import com.rupeewise.dto.Dtos.SubscriptionRequest;
import com.rupeewise.dto.Dtos.SubscriptionResponse;
import com.rupeewise.repo.SubscriptionRepository;
import com.rupeewise.util.Dates;
import com.rupeewise.web.NotFoundException;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class SubscriptionService {
    private final SubscriptionRepository repo;

    public SubscriptionService(SubscriptionRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionResponse> list(long userId) {
        return repo.findByUserIdOrderByIdAsc(userId).stream().map(SubscriptionService::toDto).toList();
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public SubscriptionResponse create(long userId, SubscriptionRequest r) {
        Subscription s = new Subscription(userId);
        apply(s, r);
        return toDto(repo.save(s));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public SubscriptionResponse update(long userId, long id, SubscriptionRequest r) {
        Subscription s = repo.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Subscription"));
        apply(s, r);
        return toDto(repo.save(s));
    }

    @Transactional
    @CacheEvict(cacheNames = {CacheNames.DASHBOARD, CacheNames.INSIGHTS}, allEntries = true)
    public void delete(long userId, long id) {
        repo.delete(repo.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Subscription")));
    }

    private void apply(Subscription s, SubscriptionRequest r) {
        s.setName(r.name().trim());
        s.setAmount(r.amount());
        s.setBillingCycle(r.billingCycle());
        s.setNextBillingDate(r.nextBillingDate());
        s.setActive(r.active() == null || r.active());
    }

    static SubscriptionResponse toDto(Subscription s) {
        // Show the upcoming renewal even if the stored date is in the past.
        LocalDate today = Dates.today();
        LocalDate next = s.getNextBillingDate();
        while (next.isBefore(today)) next = s.getBillingCycle().advance(next);
        return new SubscriptionResponse(s.getId(), s.getName(), s.getAmount(), s.getBillingCycle(), next, s.isActive(),
                s.getBillingCycle().toMonthly(s.getAmount()), ChronoUnit.DAYS.between(today, next));
    }
}
