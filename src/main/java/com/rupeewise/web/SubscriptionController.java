package com.rupeewise.web;

import com.rupeewise.dto.Dtos.SubscriptionRequest;
import com.rupeewise.dto.Dtos.SubscriptionResponse;
import com.rupeewise.security.AuthUser;
import com.rupeewise.service.SubscriptionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/subscriptions")
public class SubscriptionController {
    private final SubscriptionService service;

    public SubscriptionController(SubscriptionService service) {
        this.service = service;
    }

    @GetMapping
    public List<SubscriptionResponse> list(@AuthenticationPrincipal AuthUser user) {
        return service.list(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SubscriptionResponse create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody SubscriptionRequest r) {
        return service.create(user.id(), r);
    }

    @PutMapping("/{id}")
    public SubscriptionResponse update(@AuthenticationPrincipal AuthUser user, @PathVariable long id,
                                       @Valid @RequestBody SubscriptionRequest r) {
        return service.update(user.id(), id, r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable long id) {
        service.delete(user.id(), id);
    }
}
