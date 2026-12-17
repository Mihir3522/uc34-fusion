package com.amnex.uc34.ingestion.connector;

import com.amnex.uc34.ingestion.config.IngestProperties;
import com.amnex.uc34.ingestion.connector.GenericConnectorMapper.ExternalBatch;
import com.amnex.uc34.ingestion.device.DeviceAuthService;
import com.amnex.uc34.ingestion.telemetry.Reading;
import com.amnex.uc34.ingestion.telemetry.TelemetryBatch;
import com.amnex.uc34.ingestion.telemetry.TelemetryPublisher;
import com.amnex.uc34.ingestion.telemetry.TelemetryValidator;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/** Inbound connector endpoint. Uses the same device authentication and validation as native telemetry. */
@RestController
public class GenericConnectorController {
    private final DeviceAuthService auth;
    private final TelemetryPublisher publisher;
    private final TelemetryValidator validator;

    public GenericConnectorController(DeviceAuthService auth, TelemetryPublisher publisher, IngestProperties props) {
        this.auth = auth;
        this.publisher = publisher;
        this.validator = new TelemetryValidator(props.maxBatchReadings(), props.maxClockSkewSeconds());
    }

    @PostMapping("/ingest/v1/connectors/generic")
    public ResponseEntity<Map<String, Object>> ingest(@RequestHeader("X-Device-Id") String deviceId,
                                                      @RequestHeader("X-Api-Key") String apiKey,
                                                      @RequestBody ExternalBatch batch) {
        String asset = auth.authenticate(deviceId, apiKey);
        List<Reading> readings;
        try {
            readings = GenericConnectorMapper.toReadings(batch.records());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
        TelemetryValidator.Result r = validator.validate(new TelemetryBatch(batch.assetId(), readings), asset,
                System.currentTimeMillis());
        if (r.fatal()) {
            publisher.rejected("invalid_batch", r.rejected());
            return ResponseEntity.badRequest().body(Map.of("error", r.error()));
        }
        publisher.rejected("invalid_reading", r.rejected());
        publisher.publish("connector", deviceId, asset, r.accepted());
        return ResponseEntity.accepted().body(Map.of("accepted", r.accepted().size(), "rejected", r.rejected()));
    }
}
