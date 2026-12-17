package com.amnex.uc34.equipment.approval;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/** Workflow & Approval: a change that takes effect only after a second person approves it. */
@Entity
@Table(name = "approval_request", schema = "equipment")
public class ApprovalRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "request_type", nullable = false, length = 32)
    private String requestType;
    @Column(nullable = false, length = 128)
    private String subject;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ApprovalRules.Status status = ApprovalRules.Status.PENDING;
    @Column(name = "requested_by", nullable = false, length = 64)
    private String requestedBy;
    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt = Instant.now();
    @Column(name = "decided_by", length = 64)
    private String decidedBy;
    @Column(name = "decided_at")
    private Instant decidedAt;
    @Column(columnDefinition = "text")
    private String note;
    @Version
    private long version;

    protected ApprovalRequest() {
    }

    public ApprovalRequest(String requestType, String subject, String requestedBy, String note) {
        this.requestType = requestType;
        this.subject = subject;
        this.requestedBy = requestedBy;
        this.note = note;
    }

    public void decide(ApprovalRules.Status outcome, String by) {
        this.status = outcome;
        this.decidedBy = by;
        this.decidedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getRequestType() { return requestType; }
    public String getSubject() { return subject; }
    public ApprovalRules.Status getStatus() { return status; }
    public String getRequestedBy() { return requestedBy; }
    public Instant getRequestedAt() { return requestedAt; }
    public String getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getNote() { return note; }
}
