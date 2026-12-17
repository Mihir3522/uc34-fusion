package com.amnex.uc34.equipment.audit;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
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
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditEntry> list(@RequestParam(defaultValue = "100") int limit) {
        return repo.findAllByOrderByTsDesc(PageRequest.of(0, Math.min(Math.max(limit, 1), 1000)));
    }

    /** Who am I + roles (used by the dashboard to show/hide actions; the server still enforces them). */
    @GetMapping("/api/v1/me")
    public Map<String, Object> me(Principal p, Authentication auth) {
        List<String> roles = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_")).map(a -> a.substring(5)).toList();
        return Map.of("username", p.getName(), "roles", roles);
    }
}
