package com.amnex.uc34.equipment.document;

import java.util.Map;
import java.util.Set;

/** File & Document Management: upload rules (framework-free). */
public final class DocumentRules {
    public static final long MAX_BYTES = 10L * 1024 * 1024;
    public static final Set<String> ENTITY_TYPES = Set.of("asset", "alert");
    /** Allowed extension -> the content type the file is stored and served with. */
    public static final Map<String, String> TYPES = Map.of(
            "pdf", "application/pdf", "png", "image/png", "jpg", "image/jpeg", "jpeg", "image/jpeg",
            "txt", "text/plain", "csv", "text/csv");

    private DocumentRules() {
    }

    /** Keeps letters, digits, space, dot, dash and underscore; removes any path. */
    public static String safeName(String original) {
        String n = original == null ? "" : original.replace('\\', '/');
        n = n.substring(n.lastIndexOf('/') + 1).replaceAll("[^\\p{L}\\p{N} ._-]", "_").trim();
        while (n.startsWith(".")) {
            n = n.substring(1);
        }
        if (n.isEmpty()) {
            throw new IllegalArgumentException("file name is empty");
        }
        return n.length() > 120 ? n.substring(n.length() - 120) : n;
    }

    /** @return the content type to store; throws when the type, size or target is not allowed. */
    public static String check(String entityType, String entityId, String safeName, long size) {
        if (!ENTITY_TYPES.contains(entityType)) {
            throw new IllegalArgumentException("documents attach to an asset or an alert");
        }
        if (entityId == null || !entityId.matches("[A-Za-z0-9-]{1,32}")) {
            throw new IllegalArgumentException("invalid target id");
        }
        if (size <= 0 || size > MAX_BYTES) {
            throw new IllegalArgumentException("file must be between 1 byte and 10 MB");
        }
        int dot = safeName.lastIndexOf('.');
        String ext = dot < 0 ? "" : safeName.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
        String type = TYPES.get(ext);
        if (type == null) {
            throw new IllegalArgumentException("allowed file types: pdf, png, jpg, txt, csv");
        }
        return type;
    }
}
