package com.amnex.uc34.equipment.settings;

import com.amnex.uc34.equipment.audit.AuditService;
import com.amnex.uc34.equipment.config.AlertProperties;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Runtime configuration and feature flags. Values stored in equipment.app_setting override the deployment
 * defaults; every replica re-reads them every 30 s, so a change takes effect without a restart.
 */
@Component
public class RuntimeSettings {
    private final AppSettingRepository repo;
    private final AuditService audit;
    private final Map<String, String> defaults = new LinkedHashMap<>();
    private final Map<String, String> overrides = new ConcurrentHashMap<>();

    public RuntimeSettings(AppSettingRepository repo, AuditService audit, AlertProperties props) {
        this.repo = repo;
        this.audit = audit;
        defaults.put("alert.k", String.valueOf(props.k()));
        defaults.put("alert.n", String.valueOf(props.n()));
        defaults.put("alert.clearWindows", String.valueOf(props.clearWindows()));
        defaults.put("alert.cooldownSeconds", String.valueOf(props.cooldownSeconds()));
        defaults.put("retention.healthDays", "30");
        defaults.put("retention.alarmDays", "30");
        defaults.put("flag.notifications", "true");
        defaults.put("flag.exports", "true");
        defaults.put("flag.integrationEvents", "true");
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 1_000)
    public void refresh() {
        Map<String, String> fresh = new LinkedHashMap<>();
        repo.findAll().forEach(s -> {
            if (SettingRules.CATALOGUE.containsKey(s.getKey())) {
                fresh.put(s.getKey(), s.getValue());
            }
        });
        overrides.keySet().retainAll(fresh.keySet());
        overrides.putAll(fresh);
    }

    public String get(String key) {
        String v = overrides.get(key);
        return v != null ? v : defaults.get(key);
    }

    public int getInt(String key) {
        return Integer.parseInt(get(key));
    }

    public boolean flag(String key) {
        return Boolean.parseBoolean(get(key));
    }

    public String defaultOf(String key) {
        return defaults.get(key);
    }

    @Transactional
    public String update(String key, String rawValue, String actor) {
        String value = SettingRules.normalise(key, rawValue);
        long k = key.equals("alert.k") ? Long.parseLong(value) : getInt("alert.k");
        long n = key.equals("alert.n") ? Long.parseLong(value) : getInt("alert.n");
        SettingRules.checkPersistence(k, n);
        String before = get(key);
        AppSetting s = repo.findById(key).orElse(null);
        if (s == null) {
            repo.save(new AppSetting(key, value, actor));
        } else {
            s.set(value, actor);
        }
        overrides.put(key, value);
        audit.record(actor, "setting.update", "setting", key, Map.of("from", before, "to", value));
        return value;
    }
}
