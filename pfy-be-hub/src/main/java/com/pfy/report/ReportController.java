package com.pfy.report;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.pfy.security.AuthUser;
import com.pfy.security.Requires;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/products")
public class ReportController {

    public record NewReport(@NotBlank @Size(max = 20) String reason, @Size(max = 300) String details) {}

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @Requires
    @PostMapping("/{id}/report")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void report(AuthUser user, @PathVariable long id, @Valid @RequestBody NewReport req) {
        reports.create(user.id(), id, req.reason(), req.details());
    }
}
