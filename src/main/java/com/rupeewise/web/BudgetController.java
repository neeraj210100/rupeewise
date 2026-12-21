package com.rupeewise.web;

import com.rupeewise.dto.Dtos.BudgetRequest;
import com.rupeewise.dto.Dtos.BudgetUsage;
import com.rupeewise.security.AuthUser;
import com.rupeewise.service.BudgetService;
import com.rupeewise.util.Dates;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {
    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping
    public List<BudgetUsage> list(@AuthenticationPrincipal AuthUser user,
                                  @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return service.usage(user.id(), month != null ? month : Dates.currentMonth());
    }

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void upsert(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody BudgetRequest r) {
        service.upsert(user.id(), r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable long id) {
        service.delete(user.id(), id);
    }
}
