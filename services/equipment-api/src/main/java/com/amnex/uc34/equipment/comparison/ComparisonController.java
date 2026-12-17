package com.amnex.uc34.equipment.comparison;

import com.amnex.uc34.equipment.config.SecurityConfig;
import java.time.Instant;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/comparison")
@PreAuthorize(SecurityConfig.ANY_ROLE)
public class ComparisonController {
    private final ComparisonService service;

    public ComparisonController(ComparisonService service) {
        this.service = service;
    }

    /** Threshold baseline vs fusion over the last {@code hours} (live data on the running system). */
    @GetMapping("/summary")
    public ComparisonService.Summary summary(@RequestParam(defaultValue = "24") double hours) {
        double h = Math.min(Math.max(hours, 0.05), 24 * 30);
        Instant to = Instant.now();
        return service.summary(to.minusSeconds((long) (h * 3600)), to);
    }
}
