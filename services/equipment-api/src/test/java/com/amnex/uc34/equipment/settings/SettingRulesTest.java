package com.amnex.uc34.equipment.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SettingRulesTest {

    @Test
    void normalisesValidValues() {
        assertEquals("4", SettingRules.normalise("alert.k", " 4 "));
        assertEquals("false", SettingRules.normalise("flag.exports", "FALSE"));
    }

    @Test
    void rejectsUnknownKeyBadTypeAndOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> SettingRules.normalise("db.password", "x"));
        assertThrows(IllegalArgumentException.class, () -> SettingRules.normalise("alert.k", "three"));
        assertThrows(IllegalArgumentException.class, () -> SettingRules.normalise("alert.k", "31"));
        assertThrows(IllegalArgumentException.class, () -> SettingRules.normalise("flag.exports", "yes"));
    }

    @Test
    void persistenceCountCannotExceedWindow() {
        SettingRules.checkPersistence(3, 5);
        assertThrows(IllegalArgumentException.class, () -> SettingRules.checkPersistence(6, 5));
    }
}
