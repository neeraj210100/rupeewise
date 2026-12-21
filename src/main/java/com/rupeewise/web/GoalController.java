package com.rupeewise.web;

import com.rupeewise.dto.Dtos.ContributeRequest;
import com.rupeewise.dto.Dtos.GoalRequest;
import com.rupeewise.dto.Dtos.GoalResponse;
import com.rupeewise.security.AuthUser;
import com.rupeewise.service.GoalService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/goals")
public class GoalController {
    private final GoalService service;

    public GoalController(GoalService service) {
        this.service = service;
    }

    @GetMapping
    public List<GoalResponse> list(@AuthenticationPrincipal AuthUser user) {
        return service.list(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GoalResponse create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody GoalRequest r) {
        return service.create(user.id(), r);
    }

    @PutMapping("/{id}")
    public GoalResponse update(@AuthenticationPrincipal AuthUser user, @PathVariable long id, @Valid @RequestBody GoalRequest r) {
        return service.update(user.id(), id, r);
    }

    @PostMapping("/{id}/contribute")
    public GoalResponse contribute(@AuthenticationPrincipal AuthUser user, @PathVariable long id,
                                   @Valid @RequestBody ContributeRequest r) {
        return service.contribute(user.id(), id, r);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser user, @PathVariable long id) {
        service.delete(user.id(), id);
    }
}
