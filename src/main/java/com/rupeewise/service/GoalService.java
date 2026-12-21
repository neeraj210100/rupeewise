package com.rupeewise.service;

import com.rupeewise.domain.Goal;
import com.rupeewise.dto.Dtos.ContributeRequest;
import com.rupeewise.dto.Dtos.GoalRequest;
import com.rupeewise.dto.Dtos.GoalResponse;
import com.rupeewise.repo.GoalRepository;
import com.rupeewise.util.Dates;
import com.rupeewise.web.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class GoalService {
    private final GoalRepository repo;

    public GoalService(GoalRepository repo) {
        this.repo = repo;
    }

    @Transactional(readOnly = true)
    public List<GoalResponse> list(long userId) {
        return repo.findByUserIdOrderByIdAsc(userId).stream().map(GoalService::toDto).toList();
    }

    @Transactional
    public GoalResponse create(long userId, GoalRequest r) {
        Goal g = new Goal(userId);
        apply(g, r);
        return toDto(repo.save(g));
    }

    @Transactional
    public GoalResponse update(long userId, long id, GoalRequest r) {
        Goal g = find(userId, id);
        apply(g, r);
        return toDto(repo.save(g));
    }

    @Transactional
    public GoalResponse contribute(long userId, long id, ContributeRequest r) {
        Goal g = find(userId, id);
        g.setSavedAmount(g.getSavedAmount().add(r.amount()));
        return toDto(repo.save(g));
    }

    @Transactional
    public void delete(long userId, long id) {
        repo.delete(find(userId, id));
    }

    private Goal find(long userId, long id) {
        return repo.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException("Goal"));
    }

    private void apply(Goal g, GoalRequest r) {
        g.setName(r.name().trim());
        g.setTargetAmount(r.targetAmount());
        if (r.savedAmount() != null) g.setSavedAmount(r.savedAmount());
        g.setTargetDate(r.targetDate());
    }

    static GoalResponse toDto(Goal g) {
        int percent = g.getTargetAmount().signum() == 0 ? 0 : g.getSavedAmount().multiply(BigDecimal.valueOf(100))
                .divide(g.getTargetAmount(), 0, RoundingMode.DOWN).intValue();
        BigDecimal remaining = g.getTargetAmount().subtract(g.getSavedAmount());
        BigDecimal monthlyNeeded = null;
        LocalDate today = Dates.today();
        if (g.getTargetDate() != null && g.getTargetDate().isAfter(today) && remaining.signum() > 0) {
            long months = Math.max(1, ChronoUnit.MONTHS.between(today, g.getTargetDate()));
            monthlyNeeded = remaining.divide(BigDecimal.valueOf(months), 0, RoundingMode.CEILING);
        }
        return new GoalResponse(g.getId(), g.getName(), g.getTargetAmount(), g.getSavedAmount(), g.getTargetDate(),
                Math.min(percent, 100), monthlyNeeded);
    }
}
