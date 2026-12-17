package com.amnex.uc34.equipment.document;

import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.config.SecurityConfig;
import java.io.IOException;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** File & Document Management: attach inspection reports and photos to an asset or an alert. */
@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {
    private final DocumentRepository repo;
    private final DocumentStore store;
    private final AuditService audit;

    public DocumentController(DocumentRepository repo, DocumentStore store, AuditService audit) {
        this.repo = repo;
        this.store = store;
        this.audit = audit;
    }

    @GetMapping
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public List<Document> list(@RequestParam String entityType, @RequestParam String entityId) {
        return repo.findByEntityTypeAndEntityIdOrderByUploadedAtDesc(entityType, entityId);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('OPERATOR','RELIABILITY_ENGINEER','ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Document upload(@RequestParam String entityType, @RequestParam String entityId,
                           @RequestParam("file") MultipartFile file, Principal who) throws IOException {
        String name;
        String type;
        try {
            name = DocumentRules.safeName(file.getOriginalFilename());
            type = DocumentRules.check(entityType, entityId, name, file.getSize());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        String key = entityType + "/" + entityId + "/" + UUID.randomUUID();
        try (var in = file.getInputStream()) {
            store.put(key, in, file.getSize(), type);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
        Document d = repo.save(new Document(entityType, entityId, name, type, file.getSize(), key, who.getName()));
        audit.record(who.getName(), "document.upload", "document", String.valueOf(d.getId()),
                Map.of("target", entityType + " " + entityId, "filename", name));
        return d;
    }

    @GetMapping("/{id}/content")
    @PreAuthorize(SecurityConfig.ANY_ROLE)
    public ResponseEntity<byte[]> content(@PathVariable long id) {
        Document d = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        byte[] body;
        try {
            body = store.get(d.getObjectKey());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + d.getFilename() + "\"")
                .contentType(MediaType.parseMediaType(d.getContentType()))
                .body(body);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('RELIABILITY_ENGINEER','ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable long id, Principal who) {
        Document d = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        repo.delete(d);
        try {
            store.remove(d.getObjectKey());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        }
        audit.record(who.getName(), "document.delete", "document", String.valueOf(id),
                Map.of("filename", d.getFilename()));
    }
}
