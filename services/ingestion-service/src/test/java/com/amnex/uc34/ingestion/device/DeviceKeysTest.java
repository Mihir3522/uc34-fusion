package com.amnex.uc34.ingestion.device;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DeviceKeysTest {

    @Test
    void derivedKeyMatchesSimulatorDerivation() {
        // value computed with Python: hmac.new(secret, device_id, sha256).hexdigest() (simulator/uc34sim/live.py)
        assertEquals("2639abc6b4ca23db82449c735deea5f8c08365446ebccd00a3f59efb236aec58", DeviceKeys.derive("test-secret-0123456789", "dev-PMP-07"));
    }

    @Test
    void onlyHashIsComparedAndWrongKeyFails() {
        String key = DeviceKeys.generate();
        String hash = DeviceKeys.hash(key);
        assertEquals(64, hash.length());
        assertNotEquals(key, hash);
        assertTrue(DeviceKeys.matches(key, hash));
        assertFalse(DeviceKeys.matches(key + "x", hash));
        assertFalse(DeviceKeys.matches(null, hash));
    }

    @Test
    void shortSecretRejected() {
        assertThrows(IllegalArgumentException.class, () -> DeviceKeys.derive("short", "dev-1"));
    }
}
