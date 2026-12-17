package com.amnex.uc34.equipment.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class UserRulesTest {

    @Test
    void acceptsValidNewUser() {
        UserRules.checkNewUser("r.patel", "r.patel@example.com", List.of("OPERATOR"));
    }

    @Test
    void rejectsBadUsernameEmailAndRoles() {
        assertThrows(IllegalArgumentException.class, () -> UserRules.checkNewUser("R Patel", "a@b.co", List.of("OPERATOR")));
        assertThrows(IllegalArgumentException.class, () -> UserRules.checkNewUser("rpatel", "not-an-email", List.of("OPERATOR")));
        assertThrows(IllegalArgumentException.class, () -> UserRules.checkNewUser("rpatel", "a@b.co", List.of()));
        assertThrows(IllegalArgumentException.class, () -> UserRules.checkNewUser("rpatel", "a@b.co", List.of("ROOT")));
    }

    @Test
    void administratorCannotLockThemselvesOut() {
        assertThrows(IllegalArgumentException.class, () -> UserRules.checkNotSelfLockout("admin", "Admin", true, null));
        assertThrows(IllegalArgumentException.class,
                () -> UserRules.checkNotSelfLockout("admin", "admin", false, List.of("OPERATOR")));
        UserRules.checkNotSelfLockout("admin", "admin", false, List.of("ADMIN", "OPERATOR"));
        UserRules.checkNotSelfLockout("admin", "operator", true, null);
    }

    @Test
    void temporaryPasswordsAreLongAndDiffer() {
        String a = UserRules.temporaryPassword();
        assertEquals(14, a.length());
        assertNotEquals(a, UserRules.temporaryPassword());
    }

    @Test
    void everyRoleHasResponsibilitiesAndPermissions() {
        assertEquals(4, RoleCatalogue.ROLES.size());
        RoleCatalogue.ROLES.values().forEach(r ->
                assertTrue(!r.responsibilities().isEmpty() && !r.permissions().isEmpty()));
        assertEquals(List.of("OPERATOR", "ADMIN"), UserRules.sortedRoles(List.of("ADMIN", "OPERATOR")));
    }
}
