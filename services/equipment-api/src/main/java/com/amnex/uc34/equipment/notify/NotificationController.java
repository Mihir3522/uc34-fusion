package com.amnex.uc34.equipment.notify;

import com.amnex.uc34.equipment.config.SecurityConfig;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class NotificationController {
    private final NotificationRepository repo;

    public NotificationController(NotificationRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/api/v1/notifications")
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public List<Notification> list(@RequestParam(defaultValue = "50") int limit) {
        return repo.findAllByOrderByTsDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), 500)));
    }
}
