package com.amnex.uc34.equipment.alert;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** FR-005: turns model contributions into a ranked driver list and a plain-language explanation. */
public final class ExplanationBuilder {

    public record Driver(String sensor, double share) {
    }

    public record Explanation(List<Driver> drivers, String primary, String text, String hypothesis) {
    }

    private static final Map<String, String> LABEL = Map.of(
            "vibration", "vibration",
            "temperature", "bearing temperature",
            "current", "motor current",
            "pressure", "discharge pressure");

    private ExplanationBuilder() {
    }

    public static Explanation build(Map<String, Double> contributions, String mode, double scoreRatio) {
        List<Driver> drivers = new ArrayList<>();
        contributions.forEach((s, v) -> drivers.add(new Driver(s, v == null ? 0 : v)));
        drivers.sort(Comparator.comparingDouble(Driver::share).reversed());
        List<Driver> significant = drivers.stream().filter(d -> d.share() >= 0.15).limit(3).toList();
        if (significant.isEmpty() && !drivers.isEmpty()) {
            significant = List.of(drivers.getFirst());
        }
        String primary = drivers.isEmpty() ? "unknown" : drivers.getFirst().sensor();
        StringBuilder sb = new StringBuilder();
        sb.append("Abnormal combination in ").append(mode.toUpperCase(Locale.ROOT)).append(" mode (")
          .append(String.format(Locale.ROOT, "%.1f", scoreRatio)).append("x normal limit), driven by ");
        for (int i = 0; i < significant.size(); i++) {
            Driver d = significant.get(i);
            if (i > 0) {
                sb.append(i == significant.size() - 1 ? " and " : ", ");
            }
            sb.append(LABEL.getOrDefault(d.sensor(), d.sensor()))
              .append(String.format(Locale.ROOT, " (%.0f%%)", d.share() * 100));
        }
        sb.append('.');
        String hypothesis = hypothesis(significant.stream().map(Driver::sensor).toList());
        if (hypothesis != null) {
            sb.append(" Pattern is consistent with ").append(hypothesis).append('.');
        }
        return new Explanation(drivers, primary, sb.toString(), hypothesis);
    }

    static String hypothesis(List<String> top) {
        if (top.size() >= 2) {
            var two = new java.util.HashSet<>(top.subList(0, 2));
            if (two.containsAll(List.of("vibration", "temperature"))) {
                return "bearing wear / lubrication loss";
            }
            if (two.containsAll(List.of("pressure", "vibration"))) {
                return "cavitation (check suction side)";
            }
            if (two.containsAll(List.of("current", "temperature"))) {
                return "motor overload";
            }
            if (two.containsAll(List.of("pressure", "current"))) {
                return "hydraulic restriction or cavitation";
            }
        }
        if (!top.isEmpty() && top.getFirst().equals("pressure")) {
            return "hydraulic issue";
        }
        return null;
    }

    /**
     * Smoothed contributions for a grouped alert: a running mean for the first 10 windows, then an
     * exponential moving average (alpha 0.1, ~10 s) so the explanation follows how the fault evolves
     * (e.g. vibration first, bearing temperature joining as heat builds up) without flickering.
     */
    public static Map<String, Double> merge(Map<String, Double> avg, int n, Map<String, Double> next) {
        double alpha = Math.max(1.0 / (n + 1), 0.1);
        Map<String, Double> out = new LinkedHashMap<>();
        for (String s : next.keySet()) {
            double a = avg.getOrDefault(s, 0.0);
            out.put(s, a + alpha * (next.getOrDefault(s, 0.0) - a));
        }
        return out;
    }
}
