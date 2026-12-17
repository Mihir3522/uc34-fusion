package com.amnex.uc34.equipment.settings;

import java.util.LinkedHashMap;
import java.util.Map;

/** Configuration & Feature Flags: the catalogue of runtime settings and their validation (framework-free). */
public final class SettingRules {
    public enum Type { INT, BOOL }

    public record Spec(Type type, long min, long max, String description) {
    }

    public static final Map<String, Spec> CATALOGUE = catalogue();

    private SettingRules() {
    }

    private static Map<String, Spec> catalogue() {
        Map<String, Spec> m = new LinkedHashMap<>();
        m.put("alert.k", new Spec(Type.INT, 1, 30, "Abnormal windows needed to open an alert"));
        m.put("alert.n", new Spec(Type.INT, 1, 30, "Out of this many consecutive windows"));
        m.put("alert.clearWindows", new Spec(Type.INT, 10, 3600, "Normal seconds before the condition clears"));
        m.put("alert.cooldownSeconds", new Spec(Type.INT, 0, 86400, "Re-open instead of a new alert within seconds"));
        m.put("retention.healthDays", new Spec(Type.INT, 1, 3650, "Days of health history to keep"));
        m.put("retention.alarmDays", new Spec(Type.INT, 1, 3650, "Days of threshold alarms and notifications to keep"));
        m.put("flag.notifications", new Spec(Type.BOOL, 0, 1, "Feature flag: create notifications for new alerts"));
        m.put("flag.exports", new Spec(Type.BOOL, 0, 1, "Feature flag: allow CSV exports"));
        m.put("flag.integrationEvents", new Spec(Type.BOOL, 0, 1, "Feature flag: publish alert events for other products"));
        return java.util.Collections.unmodifiableMap(m);
    }

    /** @return the normalised value; throws IllegalArgumentException when the key or value is not allowed. */
    public static String normalise(String key, String raw) {
        Spec spec = CATALOGUE.get(key);
        if (spec == null) {
            throw new IllegalArgumentException("unknown setting " + key);
        }
        String v = raw == null ? "" : raw.trim();
        if (spec.type() == Type.BOOL) {
            if (v.equalsIgnoreCase("true") || v.equalsIgnoreCase("false")) {
                return v.toLowerCase(java.util.Locale.ROOT);
            }
            throw new IllegalArgumentException(key + " must be true or false");
        }
        long n;
        try {
            n = Long.parseLong(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + " must be a whole number");
        }
        if (n < spec.min() || n > spec.max()) {
            throw new IllegalArgumentException(key + " must be between " + spec.min() + " and " + spec.max());
        }
        return Long.toString(n);
    }

    /** Cross-field rule: the persistence count cannot exceed its window. */
    public static void checkPersistence(long k, long n) {
        if (k > n) {
            throw new IllegalArgumentException("alert.k cannot be greater than alert.n");
        }
    }
}
