package com.amnex.uc34.equipment.user;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Roles and responsibilities (framework-free). The single source for the role matrix shown in the dashboard. */
public final class RoleCatalogue {

    public record RoleInfo(String role, String title, List<String> responsibilities, List<String> permissions) {
    }

    public static final Map<String, RoleInfo> ROLES = roles();

    private RoleCatalogue() {
    }

    private static Map<String, RoleInfo> roles() {
        Map<String, RoleInfo> m = new LinkedHashMap<>();
        m.put("OPERATOR", new RoleInfo("OPERATOR", "Equipment Operator",
                List.of("Watch fleet health during the shift", "Acknowledge alerts and note the action taken",
                        "Attach inspection photos and reports"),
                List.of("View fleet, assets, alerts, comparison", "Acknowledge alerts", "Upload documents",
                        "Export CSV")));
        m.put("RELIABILITY_ENGINEER", new RoleInfo("RELIABILITY_ENGINEER", "Reliability Engineer",
                List.of("Diagnose faults from drivers and trends", "Resolve alerts with a resolution note",
                        "Retrain models and request or approve activation"),
                List.of("Everything an operator can do", "Resolve alerts", "Retrain models",
                        "Request and approve model activation", "Delete documents")));
        m.put("PLANT_MANAGER", new RoleInfo("PLANT_MANAGER", "Fleet / Plant Manager",
                List.of("Review fleet health and alert load", "Track false-alarm reduction against the baseline"),
                List.of("View fleet, assets, alerts, comparison", "Export CSV")));
        m.put("ADMIN", new RoleInfo("ADMIN", "Administrator",
                List.of("Create users and assign roles", "Manage devices and their keys",
                        "Maintain settings, feature flags and jobs", "Review the audit trail"),
                List.of("User management", "Device management", "Settings and feature flags", "Run jobs",
                        "Audit trail and its export", "Approve model activation")));
        return java.util.Collections.unmodifiableMap(m);
    }
}
