package com.amnex.uc34.equipment.audit;

import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuditController {
    private final AuditRepository repo;

    public AuditController(AuditRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/api/v1/audit")
    @PreAuthorize("hasAuthority('P_AUDIT_VIEW')")
    public List<AuditEntry> list(@RequestParam(defaultValue = "100") int limit) {
        return repo.findAllByOrderByTsDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), 1000)));
    }
}
