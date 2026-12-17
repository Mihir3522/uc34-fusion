package com.amnex.uc34.equipment.document;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentRepository extends JpaRepository<Document, Long> {
    List<Document> findByEntityTypeAndEntityIdOrderByUploadedAtDesc(String entityType, String entityId);
}
