package com.amnex.uc34.equipment.user;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Permissions (framework-free). Built-in roles carry a fixed set; an administrator can define custom
 * roles that add permissions from the delegable catalogue on top of a user's built-in role.
 * User management, settings, devices and model training are never delegable.
 */
public final class Permissions {
    public static final String ALERT_ACK = "ALERT_ACK";
    public static final String ALERT_RESOLVE = "ALERT_RESOLVE";
    public static final String DOC_UPLOAD = "DOC_UPLOAD";
    public static final String DOC_DELETE = "DOC_DELETE";
    public static final String AUDIT_VIEW = "AUDIT_VIEW";

    /** Permission code to the label shown in the dashboard, in display order. */
    public static final Map<String, String> DELEGABLE = delegable();

    private static final Map<String, Set<String>> BUILT_IN = Map.of(
            "OPERATOR", Set.of(ALERT_ACK, DOC_UPLOAD),
            "RELIABILITY_ENGINEER", Set.of(ALERT_ACK, ALERT_RESOLVE, DOC_UPLOAD, DOC_DELETE),
            "PLANT_MANAGER", Set.of(),
            "ADMIN", Set.of(ALERT_ACK, ALERT_RESOLVE, DOC_UPLOAD, DOC_DELETE, AUDIT_VIEW));

    private Permissions() {
    }

    private static Map<String, String> delegable() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(ALERT_ACK, "Acknowledge alerts");
        m.put(ALERT_RESOLVE, "Resolve alerts");
        m.put(DOC_UPLOAD, "Upload documents");
        m.put(DOC_DELETE, "Delete documents");
        m.put(AUDIT_VIEW, "View and export the audit trail");
        return Collections.unmodifiableMap(m);
    }

    /** Permissions a user holds: those of their built-in roles plus those granted by custom roles. */
    public static Set<String> effective(Collection<String> builtInRoles, Collection<String> customPermissions) {
        Set<String> out = new TreeSet<>();
        for (String role : builtInRoles) {
            out.addAll(BUILT_IN.getOrDefault(role, Set.of()));
        }
        for (String p : customPermissions) {
            if (DELEGABLE.containsKey(p)) {
                out.add(p);
            }
        }
        return out;
    }

    /** Validates a custom role definition; throws IllegalArgumentException with a message for the user. */
    public static void checkRole(String name, String title, String description, Collection<String> permissions) {
        if (name == null || !name.matches("[A-Z][A-Z0-9_]{2,31}")) {
            throw new IllegalArgumentException(
                    "role name: 3 to 32 characters; capital letters, digits and underscore, starting with a letter");
        }
        if (RoleCatalogue.ROLES.containsKey(name)) {
            throw new IllegalArgumentException("this name belongs to a built-in role");
        }
        if (title == null || title.trim().length() < 3 || title.length() > 64) {
            throw new IllegalArgumentException("title: 3 to 64 characters");
        }
        if (description != null && description.length() > 255) {
            throw new IllegalArgumentException("description: at most 255 characters");
        }
        if (permissions == null || permissions.isEmpty()) {
            throw new IllegalArgumentException("choose at least one permission");
        }
        for (String p : permissions) {
            if (!DELEGABLE.containsKey(p)) {
                throw new IllegalArgumentException("unknown permission " + p);
            }
        }
    }

    /** Stored form: codes in catalogue order, comma-separated, no duplicates. */
    public static String join(Collection<String> permissions) {
        List<String> ordered = new ArrayList<>();
        for (String p : DELEGABLE.keySet()) {
            if (permissions.contains(p)) {
                ordered.add(p);
            }
        }
        return String.join(",", ordered);
    }

    public static List<String> split(String stored) {
        List<String> out = new ArrayList<>();
        if (stored != null) {
            for (String p : stored.split(",")) {
                if (DELEGABLE.containsKey(p.trim())) {
                    out.add(p.trim());
                }
            }
        }
        return out;
    }
}
