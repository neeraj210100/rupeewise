package com.rupeewise.web;

import com.rupeewise.dto.Dtos.ImportRequest;
import com.rupeewise.dto.Dtos.ImportResult;
import com.rupeewise.dto.Dtos.StatementPreview;
import com.rupeewise.security.AuthUser;
import com.rupeewise.service.StatementService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/statements")
public class StatementController {
    private final StatementService service;

    public StatementController(StatementService service) {
        this.service = service;
    }

    /** Step 1: upload a statement PDF and get back the transactions found, without saving anything. */
    @PostMapping(value = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StatementPreview parse(@AuthenticationPrincipal AuthUser user,
                                  @RequestParam("file") MultipartFile file,
                                  @RequestParam(value = "password", required = false) String password) throws IOException {
        if (file.isEmpty()) throw new IllegalArgumentException("Empty file");
        return service.parse(user.id(), file.getBytes(), password);
    }

    /** Step 2: save the rows the user reviewed and confirmed. */
    @PostMapping("/import")
    public ImportResult importRows(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ImportRequest request) {
        return service.importRows(user.id(), request);
    }
}
