package com.amnex.uc34.ingestion.telemetry;

import com.amnex.uc34.ingestion.config.IngestProperties;
import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Fixed-window per-device rate limit in Valkey (fails open if Valkey is unreachable). */
@Component
public class RateLimiter {
    private final StringRedisTemplate valkey;
    private final IngestProperties props;

    public RateLimiter(StringRedisTemplate valkey, IngestProperties props) {
        this.valkey = valkey;
        this.props = props;
    }

    public boolean allow(String deviceId, int readings) {
        String key = "uc34:rate:" + deviceId + ":" + (System.currentTimeMillis() / 1000);
        try {
            Long n = valkey.opsForValue().increment(key, readings);
            if (n != null && n == readings) {
                valkey.expire(key, Duration.ofSeconds(3));
            }
            return n == null || n <= props.maxReadingsPerSecond();
        } catch (RuntimeException e) {
            return true;
        }
    }
}
