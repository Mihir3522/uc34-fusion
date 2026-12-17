package com.amnex.uc34.equipment.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class DocumentRulesTest {

    @Test
    void stripsPathsAndUnsafeCharacters() {
        assertEquals("report 1.pdf", DocumentRules.safeName("C:\\Users\\me\\report 1.pdf"));
        assertEquals("etc_passwd.txt", DocumentRules.safeName("../../etc<passwd.txt"));
        assertEquals("hidden.txt", DocumentRules.safeName("..hidden.txt"));
        assertThrows(IllegalArgumentException.class, () -> DocumentRules.safeName("///"));
    }

    @Test
    void acceptsAllowedTypesOnly() {
        assertEquals("application/pdf", DocumentRules.check("asset", "PMP-07", "inspection.PDF", 1000));
        assertEquals("image/jpeg", DocumentRules.check("alert", "41", "bearing.jpg", 1000));
        assertThrows(IllegalArgumentException.class, () -> DocumentRules.check("asset", "PMP-07", "run.exe", 1000));
        assertThrows(IllegalArgumentException.class, () -> DocumentRules.check("asset", "PMP-07", "page.html", 1000));
    }

    @Test
    void rejectsBadTargetAndSize() {
        assertThrows(IllegalArgumentException.class, () -> DocumentRules.check("user", "1", "a.pdf", 10));
        assertThrows(IllegalArgumentException.class, () -> DocumentRules.check("asset", "../x", "a.pdf", 10));
        assertThrows(IllegalArgumentException.class, () -> DocumentRules.check("asset", "PMP-07", "a.pdf", 0));
        assertThrows(IllegalArgumentException.class,
                () -> DocumentRules.check("asset", "PMP-07", "a.pdf", DocumentRules.MAX_BYTES + 1));
    }
}
