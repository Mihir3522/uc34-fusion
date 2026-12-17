package com.amnex.uc34.equipment.alert;

/**
 * DOM-05 alert policy (framework-free; mirrored by fusion-engine/app/core/policy.py for offline KPIs).
 *
 * <ul>
 *   <li><b>Persistence (k-of-n):</b> open when at least K of the last N windows are anomalous.</li>
 *   <li><b>Grouping / dedup:</b> while an alert is active, anomalous windows only UPDATE it.</li>
 *   <li><b>Clear:</b> the episode clears after {@code clearWindows} consecutive normal windows.</li>
 *   <li><b>Cooldown suppression:</b> a new episode within {@code cooldownMs} of the last clear REOPENS
 *       the same alert instead of creating a new one.</li>
 * </ul>
 */
public final class AlertPolicy {

    public enum Decision { NONE, CREATE, REOPEN, UPDATE, CLEAR }

    /** Per-asset policy memory (persisted in equipment.alert_policy_state). */
    public static final class Memory {
        public int flags;
        public int normalRun;
        public boolean active;
        public Long clearedAtMs;
    }

    private final int k;
    private final int n;
    private final int clearWindows;
    private final long cooldownMs;

    public AlertPolicy(int k, int n, int clearWindows, long cooldownMs) {
        if (k < 1 || n < k || n > 30) {
            throw new IllegalArgumentException("require 1 <= k <= n <= 30");
        }
        this.k = k;
        this.n = n;
        this.clearWindows = clearWindows;
        this.cooldownMs = cooldownMs;
    }

    public static AlertPolicy defaults() {
        return new AlertPolicy(3, 5, 120, 600_000L);
    }

    public Decision step(Memory m, long windowEndMs, boolean anomalous) {
        m.flags = ((m.flags << 1) | (anomalous ? 1 : 0)) & ((1 << n) - 1);
        if (m.active) {
            if (anomalous) {
                m.normalRun = 0;
                return Decision.UPDATE;
            }
            m.normalRun++;
            if (m.normalRun >= clearWindows) {
                m.active = false;
                m.clearedAtMs = windowEndMs;
                return Decision.CLEAR;
            }
            return Decision.NONE;
        }
        if (Integer.bitCount(m.flags) >= k) {
            m.active = true;
            m.normalRun = 0;
            if (m.clearedAtMs != null && windowEndMs - m.clearedAtMs <= cooldownMs) {
                return Decision.REOPEN;
            }
            return Decision.CREATE;
        }
        return Decision.NONE;
    }
}
