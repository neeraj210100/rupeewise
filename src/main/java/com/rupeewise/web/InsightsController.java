package com.rupeewise.web;

import com.rupeewise.domain.Category;
import com.rupeewise.dto.Dtos.CategoryMeta;
import com.rupeewise.dto.Dtos.DashboardSummary;
import com.rupeewise.dto.Dtos.Insight;
import com.rupeewise.security.AuthUser;
import com.rupeewise.service.DashboardService;
import com.rupeewise.service.DemoDataService;
import com.rupeewise.service.InsightService;
import com.rupeewise.util.Dates;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;

/** Dashboard, AI insights, category metadata and sample data. */
@RestController
@RequestMapping("/api")
public class InsightsController {
    private final DashboardService dashboard;
    private final InsightService insights;
    private final DemoDataService demo;

    public InsightsController(DashboardService dashboard, InsightService insights, DemoDataService demo) {
        this.dashboard = dashboard;
        this.insights = insights;
        this.demo = demo;
    }

    @GetMapping("/dashboard")
    public DashboardSummary dashboard(@AuthenticationPrincipal AuthUser user,
                                      @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return dashboard.summary(user.id(), month != null ? month : Dates.currentMonth());
    }

    @GetMapping("/insights")
    public List<Insight> insights(@AuthenticationPrincipal AuthUser user) {
        return insights.forCurrentMonth(user.id());
    }

    @GetMapping("/meta/categories")
    public List<CategoryMeta> categories() {
        return Arrays.stream(Category.values()).map(c -> new CategoryMeta(c.name(), c.label(), c.isIncome())).toList();
    }

    @PostMapping("/demo/seed")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void seed(@AuthenticationPrincipal AuthUser user) {
        demo.seed(user.id());
    }
}
