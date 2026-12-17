package com.amnex.uc34.equipment.approval;

import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.config.SecurityConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Workflow & Approval (maker-checker). An engineer requests activation of a model version; a different
 * engineer or administrator approves, and only then is the model activated in the fusion engine.
 */
@RestController
@RequestMapping("/api/v1/approvals")
public class ApprovalController {
    public static final String MODEL_ACTIVATION = "MODEL_ACTIVATION";
    private static final String DECIDERS = "hasAnyRole('RELIABILITY_ENGINEER','ADMIN')";

    private final ApprovalRepository repo;
    private final ModelActivationClient models;
    private final AuditService audit;

    public ApprovalController(ApprovalRepository repo, ModelActivationClient models, AuditService audit) {
        this.repo = repo;
        this.models = models;
        this.audit = audit;
    }

    public record CreateRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9._-]{1,128}") String subject,
                                @Size(max = 1000) String note) {
    }

    @GetMapping
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public List<ApprovalRequest> list() {
        return repo.findAllByOrderByRequestedAtDesc(PageRequest.of(0, 100));
    }

    @PostMapping
    @PreAuthorize(DECIDERS)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public ApprovalRequest request(@Valid @RequestBody CreateRequest req, @AuthenticationPrincipal Jwt jwt) {
        String who = name(jwt);
        if (repo.existsByRequestTypeAndSubjectAndStatus(MODEL_ACTIVATION, req.subject(),
                ApprovalRules.Status.PENDING)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "an approval is already pending for this model");
        }
        ApprovalRequest saved = repo.save(new ApprovalRequest(MODEL_ACTIVATION, req.subject(), who, req.note()));
        audit.record(who, "approval.request", "approval", String.valueOf(saved.getId()),
                Map.of("type", MODEL_ACTIVATION, "subject", req.subject()));
        return saved;
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize(DECIDERS)
    @Transactional
    public ApprovalRequest approve(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        ApprovalRequest r = find(id);
        String who = name(jwt);
        check(r, who);
        int status = models.activate(r.getSubject(), jwt.getTokenValue());
        if (status != 200) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "fusion engine did not activate the model (status " + status + ")");
        }
        r.decide(ApprovalRules.Status.APPROVED, who);
        audit.record(who, "approval.approve", "approval", String.valueOf(id),
                Map.of("subject", r.getSubject(), "requestedBy", r.getRequestedBy()));
        return r;
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize(DECIDERS)
    @Transactional
    public ApprovalRequest reject(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        ApprovalRequest r = find(id);
        String who = name(jwt);
        check(r, who);
        r.decide(ApprovalRules.Status.REJECTED, who);
        audit.record(who, "approval.reject", "approval", String.valueOf(id), Map.of("subject", r.getSubject()));
        return r;
    }

    private ApprovalRequest find(long id) {
        return repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static void check(ApprovalRequest r, String who) {
        String refusal = ApprovalRules.refusal(r.getStatus(), r.getRequestedBy(), who);
        if (refusal != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, refusal);
        }
    }

    private static String name(Jwt jwt) {
        String n = jwt.getClaimAsString("preferred_username");
        return n != null ? n : jwt.getSubject();
    }
}
