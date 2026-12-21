package com.rupeewise.web;

import com.rupeewise.domain.Category;
import com.rupeewise.domain.TxnType;
import com.rupeewise.dto.Dtos.TxnRequest;
import com.rupeewise.dto.Dtos.TxnResponse;
import com.rupeewise.security.AuthUser;
import com.rupeewise.service.TransactionService;
import com.rupeewise.util.Dates;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {
    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @GetMapping
    public List<TxnResponse> list(@AuthenticationPrincipal AuthUser user,
                                  @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
                                  @RequestParam(required = false) TxnType type,
                                  @RequestParam(required = false) Category category,
                                  @RequestParam(required = false) String q) {
        return service.list(user.id(), month != null ? month : Dates.currentMonth(), type, category, q);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TxnResponse create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody TxnRequest r) {
        return service.create(user.id(), r);
    }

    @PutMapping("/{id}")
    public TxnResponse update(@AuthenticationPrincipal AuthUser user, @PathVariable long id, @Valid @RequestBody TxnRequest r) {
        return service.update(user.id(), id, r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable long id) {
        service.delete(user.id(), id);
    }

    /** Smart categorisation preview used by the "add transaction" form. */
    @GetMapping("/suggest-category")
    public Map<String, Object> suggest(@RequestParam String description, @RequestParam(defaultValue = "EXPENSE") TxnType type) {
        Category c = service.suggest(description, type);
        return Map.of("category", c, "label", c.label());
    }
}
