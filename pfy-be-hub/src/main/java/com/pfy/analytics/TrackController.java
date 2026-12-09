package com.pfy.analytics;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/track")
public class TrackController {

    public record View(@NotBlank @Size(max = 200) @Pattern(regexp = "^/[^\\s?#]*$", message = "Invalid path") String path,
                       @NotBlank @Size(max = 40) @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Invalid visitor") String visitor) {}

    private final AnalyticsService analytics;

    public TrackController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void track(@Valid @RequestBody View v) {
        analytics.pageView(v.path(), v.visitor());
    }
}
