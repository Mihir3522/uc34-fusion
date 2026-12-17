package com.amnex.uc34.equipment.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.amnex.uc34.equipment.alert.AlertPolicy.Decision;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Same scenarios as fusion-engine/tests/test_policy.py — Java and Python policies must agree. */
class AlertPolicyTest {

    static List<Decision> run(boolean... flags) {
        AlertPolicy p = AlertPolicy.defaults();
        AlertPolicy.Memory m = new AlertPolicy.Memory();
        List<Decision> out = new ArrayList<>();
        for (int i = 0; i < flags.length; i++) {
            Decision d = p.step(m, i * 1000L, flags[i]);
            if (d != Decision.NONE) {
                out.add(d);
            }
        }
        return out;
    }

    static boolean[] seq(Object... parts) {
        List<Boolean> l = new ArrayList<>();
        for (int i = 0; i < parts.length; i += 2) {
            l.addAll(Collections.nCopies((Integer) parts[i + 1], (Boolean) parts[i]));
        }
        boolean[] b = new boolean[l.size()];
        for (int i = 0; i < b.length; i++) {
            b[i] = l.get(i);
        }
        return b;
    }

    @Test
    void kOfNOpensOnceThenGroups() {
        List<Decision> d = run(seq(true, 1, false, 1, true, 52));
        assertEquals(1, Collections.frequency(d, Decision.CREATE));
        assertTrue(Collections.frequency(d, Decision.UPDATE) >= 50);
    }

    @Test
    void isolatedSpikesDoNotAlert() {
        assertTrue(run(seq(false, 10, true, 1, false, 10, true, 2, false, 10)).isEmpty());
    }

    @Test
    void reopenWithinCooldownIsNotANewAlert() {
        List<Decision> d = run(seq(true, 5, false, 130, true, 5));
        assertEquals(1, Collections.frequency(d, Decision.CREATE));
        assertEquals(1, Collections.frequency(d, Decision.CLEAR));
        assertEquals(1, Collections.frequency(d, Decision.REOPEN));
    }

    @Test
    void newAlertAfterCooldown() {
        assertEquals(2, Collections.frequency(run(seq(true, 5, false, 800, true, 5)), Decision.CREATE));
    }
}
