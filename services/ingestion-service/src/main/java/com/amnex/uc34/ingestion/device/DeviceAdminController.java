package com.amnex.uc34.ingestion.device;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Device administration (ADMIN only). A new or rotated key is returned exactly once. */
@RestController
@RequestMapping("/ingest/v1/admin/devices")
@PreAuthorize("hasRole('ADMIN')")
public class DeviceAdminController {
    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    private final DeviceRepository repo;
    private final DeviceAuthService auth;

    public DeviceAdminController(DeviceRepository repo, DeviceAuthService auth) {
        this.repo = repo;
        this.auth = auth;
    }

    public record DeviceView(String deviceId, String assetId, boolean enabled, Instant createdAt, Instant lastSeenAt) {
        static DeviceView of(Device d) {
            return new DeviceView(d.getDeviceId(), d.getAssetId(), d.isEnabled(), d.getCreatedAt(), d.getLastSeenAt());
        }
    }

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_.-]{3,64}") String deviceId,
            @NotBlank @Pattern(regexp = "[A-Z0-9-]{3,32}") String assetId) {
    }

    public record IssuedKey(String deviceId, String assetId, String apiKey) {
    }

    @GetMapping
    public List<DeviceView> list() {
        return repo.findAll().stream().map(DeviceView::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IssuedKey register(@Valid @RequestBody RegisterRequest req, Principal who) {
        if (repo.existsById(req.deviceId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "device exists");
        }
        String key = DeviceKeys.generate();
        repo.save(new Device(req.deviceId(), req.assetId(), DeviceKeys.hash(key)));
        AUDIT.info("device.register device={} asset={} by={}", req.deviceId(), req.assetId(), who.getName());
        return new IssuedKey(req.deviceId(), req.assetId(), key);
    }

    @PostMapping("/{deviceId}/rotate")
    public IssuedKey rotate(@PathVariable String deviceId, Principal who) {
        Device d = repo.findById(deviceId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String key = DeviceKeys.generate();
        d.setKeyHash(DeviceKeys.hash(key));
        repo.save(d);
        auth.evict(deviceId);
        AUDIT.info("device.rotate device={} by={}", deviceId, who.getName());
        return new IssuedKey(deviceId, d.getAssetId(), key);
    }

    @PostMapping("/{deviceId}/disable")
    public DeviceView disable(@PathVariable String deviceId, Principal who) {
        Device d = repo.findById(deviceId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        d.setEnabled(false);
        repo.save(d);
        auth.evict(deviceId);
        AUDIT.info("device.disable device={} by={}", deviceId, who.getName());
        return DeviceView.of(d);
    }
}
