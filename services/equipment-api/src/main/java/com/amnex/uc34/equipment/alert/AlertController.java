package com.amnex.uc34.equipment.alert;

import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.common.Json;
import com.amnex.uc34.equipment.config.SecurityConfig;
import com.amnex.uc34.equipment.connector.IntegrationPublisher;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** FR-009 alert lifecycle; every change is written to the audit trail. */
@RestController
@RequestMapping("/api/v1/alerts")
public class AlertController {
    private final AlertRepository repo;
    private final AuditService audit;
    private final Json json;
    private final IntegrationPublisher integration;

    public AlertController(AlertRepository repo, AuditService audit, Json json, IntegrationPublisher integration) {
        this.integration = integration;
        this.repo = repo;
        this.audit = audit;
        this.json = json;
    }

    public record ActionRequest(@Size(max = 1000) String note) {
    }

    @GetMapping
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public List<AlertView> list(@RequestParam(required = false) Alert.Status status,
                                @RequestParam(required = false) String assetId,
                                @RequestParam(defaultValue = "100") int limit) {
        return repo.search(status, assetId, PageRequest.of(0, Math.min(Math.max(limit, 1), 500))).stream()
                .map(this::view).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public AlertView get(@PathVariable long id) {
        return view(find(id));
    }

    @PostMapping("/{id}/acknowledge")
    @PreAuthorize("hasAnyRole('OPERATOR','RELIABILITY_ENGINEER','ADMIN')")
    @Transactional
    public AlertView acknowledge(@PathVariable long id, @RequestBody(required = false) ActionRequest req,
                                 Principal who) {
        Alert a = find(id);
        try {
            a.acknowledge(who.getName(), req == null ? null : req.note());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        audit.record(who.getName(), "alert.acknowledge", "alert", String.valueOf(id),
                Map.of("assetId", a.getAssetId(), "note", req == null || req.note() == null ? "" : req.note()));
        integration.publish("alert.acknowledged", a);
        return view(a);
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasAnyRole('RELIABILITY_ENGINEER','ADMIN')")
    @Transactional
    public AlertView resolve(@PathVariable long id, @RequestBody(required = false) ActionRequest req, Principal who) {
        Alert a = find(id);
        try {
            a.resolve(who.getName(), req == null ? null : req.note());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        audit.record(who.getName(), "alert.resolve", "alert", String.valueOf(id),
                Map.of("assetId", a.getAssetId(), "note", req == null || req.note() == null ? "" : req.note()));
        integration.publish("alert.resolved", a);
        return view(a);
    }

    private Alert find(long id) {
        return repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private AlertView view(Alert a) {
        return AlertView.of(a, json.doubleMap(a.getDrivers()));
    }
}
