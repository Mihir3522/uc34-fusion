package com.amnex.uc34.equipment.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "audit_log", schema = "equipment")
public class AuditEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Instant ts = Instant.now();
    @Column(nullable = false, length = 64)
    private String actor;
    @Column(nullable = false, length = 64)
    private String action;
    @Column(name = "entity_type", length = 32)
    private String entityType;
    @Column(name = "entity_id", length = 64)
    private String entityId;
    @Column(columnDefinition = "text")
    private String details;

    protected AuditEntry() {
    }

    public AuditEntry(String actor, String action, String entityType, String entityId, String details) {
        this.actor = actor;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.details = details;
    }

    public Long getId() { return id; }
    public Instant getTs() { return ts; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public String getDetails() { return details; }
}
