package com.amnex.uc34.equipment.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PermissionsTest {

    @Test
    void builtInRolesKeepTheirOriginalRights() {
        assertEquals(Set.of("ALERT_ACK", "DOC_UPLOAD"), Permissions.effective(List.of("OPERATOR"), List.of()));
        assertEquals(Set.of(), Permissions.effective(List.of("PLANT_MANAGER"), List.of()));
        assertFalse(Permissions.effective(List.of("RELIABILITY_ENGINEER"), List.of()).contains("AUDIT_VIEW"));
        assertEquals(Permissions.DELEGABLE.keySet(), Permissions.effective(List.of("ADMIN"), List.of()));
    }

    @Test
    void customRoleAddsPermissionsOnTopOfTheBuiltInRole() {
        Set<String> p = Permissions.effective(List.of("PLANT_MANAGER"), List.of("ALERT_RESOLVE", "AUDIT_VIEW"));
        assertEquals(Set.of("ALERT_RESOLVE", "AUDIT_VIEW"), p);
    }

    @Test
    void unknownPermissionCodesGrantNothing() {
        assertEquals(Set.of(), Permissions.effective(List.of("PLANT_MANAGER"), List.of("USER_MANAGE", "ROOT")));
    }

    @Test
    void acceptsValidRoleDefinition() {
        Permissions.checkRole("SHIFT_SUPERVISOR", "Shift supervisor", null, List.of("ALERT_RESOLVE"));
    }

    @Test
    void rejectsBadRoleDefinitions() {
        assertThrows(IllegalArgumentException.class,
                () -> Permissions.checkRole("shift", "Shift supervisor", null, List.of("ALERT_ACK")));
        assertThrows(IllegalArgumentException.class,
                () -> Permissions.checkRole("ADMIN", "Second admin", null, List.of("ALERT_ACK")));
        assertThrows(IllegalArgumentException.class,
                () -> Permissions.checkRole("SHIFT_LEAD", "x", null, List.of("ALERT_ACK")));
        assertThrows(IllegalArgumentException.class,
                () -> Permissions.checkRole("SHIFT_LEAD", "Shift lead", null, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Permissions.checkRole("SHIFT_LEAD", "Shift lead", null, List.of("USER_MANAGE")));
    }

    @Test
    void storedFormIsOrderedAndRoundTrips() {
        String stored = Permissions.join(List.of("AUDIT_VIEW", "ALERT_ACK", "AUDIT_VIEW"));
        assertEquals("ALERT_ACK,AUDIT_VIEW", stored);
        assertEquals(List.of("ALERT_ACK", "AUDIT_VIEW"), Permissions.split(stored));
        assertTrue(Permissions.split("ROOT,").isEmpty());
    }
}
