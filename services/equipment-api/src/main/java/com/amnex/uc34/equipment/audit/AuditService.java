package com.amnex.uc34.equipment.audit;

import com.amnex.uc34.equipment.common.Json;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Audit Trail & Activity Log (NFR-10). Joins the caller's transaction so audit and change commit together. */
@Service
public class AuditService {
    private final AuditRepository repo;
    private final Json json;

    public AuditService(AuditRepository repo, Json json) {
        this.repo = repo;
        this.json = json;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void record(String actor, String action, String entityType, String entityId, Map<String, ?> details) {
        repo.save(new AuditEntry(actor, action, entityType, entityId, json.write(details)));
    }
}
