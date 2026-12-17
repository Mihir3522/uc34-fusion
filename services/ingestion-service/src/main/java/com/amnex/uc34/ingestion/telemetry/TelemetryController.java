package com.amnex.uc34.ingestion.telemetry;

import com.amnex.uc34.ingestion.config.IngestProperties;
import com.amnex.uc34.ingestion.device.DeviceAuthService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FR-001: HTTPS batch ingestion. Devices authenticate with X-Device-Id + X-Api-Key. */
@RestController
@RequestMapping("/ingest/v1")
public class TelemetryController {
    private final DeviceAuthService auth;
    private final TelemetryPublisher publisher;
    private final RateLimiter rateLimiter;
    private final TelemetryValidator validator;

    public TelemetryController(DeviceAuthService auth, TelemetryPublisher publisher, RateLimiter rateLimiter,
                               IngestProperties props) {
        this.auth = auth;
        this.publisher = publisher;
        this.rateLimiter = rateLimiter;
        this.validator = new TelemetryValidator(props.maxBatchReadings(), props.maxClockSkewSeconds());
    }

    @PostMapping("/telemetry")
    public ResponseEntity<Map<String, Object>> telemetry(@RequestHeader("X-Device-Id") String deviceId,
                                                         @RequestHeader("X-Api-Key") String apiKey,
                                                         @RequestBody TelemetryBatch batch) {
        String asset = auth.authenticate(deviceId, apiKey);
        TelemetryValidator.Result r = validator.validate(batch, asset, System.currentTimeMillis());
        if (r.fatal()) {
            publisher.rejected("invalid_batch", r.rejected());
            return ResponseEntity.badRequest().body(Map.of("error", r.error()));
        }
        if (!rateLimiter.allow(deviceId, r.accepted().size())) {
            publisher.rejected("rate_limited", r.accepted().size());
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(Map.of("error", "rate limit"));
        }
        publisher.rejected("invalid_reading", r.rejected());
        publisher.publish("https", deviceId, asset, r.accepted());
        return ResponseEntity.accepted().body(Map.of("accepted", r.accepted().size(), "rejected", r.rejected()));
    }

    @PostMapping("/labels")
    public ResponseEntity<Void> label(@RequestHeader("X-Device-Id") String deviceId,
                                      @RequestHeader("X-Api-Key") String apiKey,
                                      @RequestBody LabelEvent label) {
        String asset = auth.authenticate(deviceId, apiKey);
        if (!asset.equals(label.assetId()) || label.end() < label.start()) {
            return ResponseEntity.badRequest().build();
        }
        publisher.publishLabel(label);
        return ResponseEntity.accepted().build();
    }
}
