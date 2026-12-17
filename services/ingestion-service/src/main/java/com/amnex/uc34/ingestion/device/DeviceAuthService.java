package com.amnex.uc34.ingestion.device;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Authenticates devices. The device record (asset + key hash) is cached in Valkey for 5 minutes so the
 * hot path does not hit PostgreSQL; disabling or rotating a device evicts the cache entry.
 */
@Service
public class DeviceAuthService {
    private static final Logger LOG = LoggerFactory.getLogger(DeviceAuthService.class);
    private static final Duration TTL = Duration.ofMinutes(5);

    private final DeviceRepository repo;
    private final StringRedisTemplate valkey;
    private final Map<String, Instant> lastTouch = new ConcurrentHashMap<>();

    public DeviceAuthService(DeviceRepository repo, StringRedisTemplate valkey) {
        this.repo = repo;
        this.valkey = valkey;
    }

    /** @return the asset bound to the device; 401 when the device or key is unknown or disabled. */
    public String authenticate(String deviceId, String apiKey) {
        if (deviceId == null || apiKey == null || deviceId.length() > 64) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "device credentials required");
        }
        String[] cached = readCache(deviceId);
        if (cached == null) {
            Device d = repo.findById(deviceId).filter(Device::isEnabled).orElse(null);
            if (d == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "unknown device");
            }
            cached = new String[] {d.getAssetId(), d.getKeyHash()};
            writeCache(deviceId, cached);
        }
        if (!DeviceKeys.matches(apiKey, cached[1])) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid device key");
        }
        touch(deviceId);
        return cached[0];
    }

    public void evict(String deviceId) {
        try {
            valkey.delete(cacheKey(deviceId));
        } catch (RuntimeException e) {
            LOG.warn("Valkey evict failed for {}", deviceId);
        }
    }

    private void touch(String deviceId) {
        Instant now = Instant.now();
        Instant prev = lastTouch.get(deviceId);
        if (prev == null || prev.isBefore(now.minusSeconds(30))) {
            lastTouch.put(deviceId, now);
            repo.touch(deviceId, now);
        }
    }

    private String[] readCache(String deviceId) {
        try {
            String v = valkey.opsForValue().get(cacheKey(deviceId));
            return v == null ? null : v.split("\\|", 2);
        } catch (RuntimeException e) {
            return null; // cache is an optimisation only
        }
    }

    private void writeCache(String deviceId, String[] v) {
        try {
            valkey.opsForValue().set(cacheKey(deviceId), v[0] + "|" + v[1], TTL);
        } catch (RuntimeException e) {
            LOG.debug("Valkey unavailable; continuing without cache");
        }
    }

    private static String cacheKey(String deviceId) {
        return "uc34:device:" + deviceId;
    }
}
