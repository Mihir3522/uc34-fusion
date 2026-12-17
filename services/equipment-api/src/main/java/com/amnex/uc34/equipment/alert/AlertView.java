package com.amnex.uc34.equipment.alert;

import java.time.Instant;
import java.util.Map;

public record AlertView(Long id, String assetId, String status, boolean active, String severity, String mode,
                        String primaryDriver, Map<String, Double> drivers, String explanation, String hypothesis,
                        Instant triggerWindowEnd, Instant createdAt, Instant lastSeenAt, Instant clearedAt,
                        int occurrences, int reopenCount, double peakRatio, double minHealth, long latencyMs,
                        String modelVersion, String acknowledgedBy, Instant acknowledgedAt, String resolvedBy,
                        Instant resolvedAt, String note) {

    public static AlertView of(Alert a, Map<String, Double> drivers) {
        return new AlertView(a.getId(), a.getAssetId(), a.getStatus().name(), a.isActive(),
                a.getSeverity() == null ? null : a.getSeverity().name(), a.getMode(), a.getPrimaryDriver(), drivers,
                a.getExplanation(), a.getHypothesis(), a.getTriggerWindowEnd(), a.getCreatedAt(), a.getLastSeenAt(),
                a.getClearedAt(), a.getOccurrences(), a.getReopenCount(), a.getPeakRatio(), a.getMinHealth(),
                a.getLatencyMs(), a.getModelVersion(), a.getAcknowledgedBy(), a.getAcknowledgedAt(),
                a.getResolvedBy(), a.getResolvedAt(), a.getNote());
    }
}
