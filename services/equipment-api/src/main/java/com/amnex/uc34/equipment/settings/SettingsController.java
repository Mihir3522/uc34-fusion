package com.amnex.uc34.equipment.settings;

import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Administration Console: view and change runtime settings and feature flags (ADMIN only, audited). */
@RestController
@RequestMapping("/api/v1/admin/settings")
@PreAuthorize("hasRole('ADMIN')")
public class SettingsController {
    private final RuntimeSettings settings;
    private final boolean webhookConfigured;

    public SettingsController(RuntimeSettings settings, @Value("${uc34.notify.webhook-url:}") String webhookUrl) {
        this.settings = settings;
        this.webhookConfigured = webhookUrl != null && !webhookUrl.isBlank();
    }

    public record SettingView(String key, String value, String defaultValue, String type, long min, long max,
                              String description, boolean editable) {
    }

    public record UpdateRequest(@NotNull String value) {
    }

    @GetMapping
    public List<SettingView> list() {
        List<SettingView> out = new ArrayList<>();
        SettingRules.CATALOGUE.forEach((k, spec) -> out.add(new SettingView(k, settings.get(k),
                settings.defaultOf(k), spec.type().name(), spec.min(), spec.max(), spec.description(), true)));
        out.add(new SettingView("notify.webhookConfigured", String.valueOf(webhookConfigured), "false", "BOOL", 0, 1,
                "Notification webhook configured (set at deployment)", false));
        return out;
    }

    @PutMapping("/{key}")
    public SettingView update(@PathVariable String key, @RequestBody UpdateRequest req, Principal who) {
        try {
            settings.update(key, req.value(), who.getName());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        return list().stream().filter(s -> s.key().equals(key)).findFirst().orElseThrow();
    }
}
