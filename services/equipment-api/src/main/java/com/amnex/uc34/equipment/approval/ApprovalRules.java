package com.amnex.uc34.equipment.approval;

/** Maker-checker rules (framework-free): the person who decides must not be the person who requested. */
public final class ApprovalRules {
    public enum Status { PENDING, APPROVED, REJECTED }

    private ApprovalRules() {
    }

    /** @return null when the decision is allowed, otherwise the reason it is refused. */
    public static String refusal(Status current, String requestedBy, String decider) {
        if (current != Status.PENDING) {
            return "request is already " + current.name().toLowerCase(java.util.Locale.ROOT);
        }
        if (decider == null || decider.isBlank()) {
            return "decider unknown";
        }
        if (decider.equalsIgnoreCase(requestedBy)) {
            return "maker-checker: the requester cannot decide their own request";
        }
        return null;
    }
}
