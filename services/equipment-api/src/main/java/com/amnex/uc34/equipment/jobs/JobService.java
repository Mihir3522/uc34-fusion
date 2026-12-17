package com.amnex.uc34.equipment.jobs;

import com.amnex.uc34.equipment.comparison.ComparisonService;
import com.amnex.uc34.equipment.notify.Notification;
import com.amnex.uc34.equipment.notify.NotificationRepository;
import com.amnex.uc34.equipment.settings.RuntimeSettings;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Scheduler & Background Jobs, and the Retention part of Backup, Recovery & Retention.
 *
 * <ul>
 *   <li><b>retention-purge</b> (daily 02:00): deletes health history, threshold alarms, notifications and
 *       job history older than the configured number of days. Alerts and the audit trail are never purged.</li>
 *   <li><b>daily-summary</b> (daily 08:00): posts a fleet summary of the last 24 h as a notification.</li>
 * </ul>
 * A PostgreSQL advisory lock makes sure only one replica runs a job at a time. Every run is recorded.
 */
@Service
public class JobService {
    private static final Logger LOG = LoggerFactory.getLogger(JobService.class);
    public static final Map<String, String> JOBS = jobs();

    private final JdbcTemplate jdbc;
    private final JobRunRepository runs;
    private final RuntimeSettings settings;
    private final ComparisonService comparison;
    private final NotificationRepository notifications;

    public JobService(JdbcTemplate jdbc, JobRunRepository runs, RuntimeSettings settings,
                      ComparisonService comparison, NotificationRepository notifications) {
        this.jdbc = jdbc;
        this.runs = runs;
        this.settings = settings;
        this.comparison = comparison;
        this.notifications = notifications;
    }

    private static Map<String, String> jobs() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("retention-purge", "Daily 02:00 · delete history older than the retention settings");
        m.put("daily-summary", "Daily 08:00 · fleet summary of the last 24 h as a notification");
        return java.util.Collections.unmodifiableMap(m);
    }

    /** @return the recorded run, or null when another replica holds the lock. */
    @Transactional
    public JobRun run(String name, String triggeredBy) {
        if (!JOBS.containsKey(name)) {
            throw new IllegalArgumentException("unknown job " + name);
        }
        Boolean locked = jdbc.queryForObject("select pg_try_advisory_xact_lock(?)", Boolean.class,
                (long) name.hashCode());
        if (!Boolean.TRUE.equals(locked)) {
            return null;
        }
        Instant started = Instant.now();
        String status = "OK";
        String detail;
        try {
            detail = name.equals("retention-purge") ? purge() : summary();
        } catch (RuntimeException e) {
            status = "FAILED";
            detail = String.valueOf(e.getMessage());
            LOG.warn("job {} failed: {}", name, detail);
        }
        return runs.save(new JobRun(name, triggeredBy, started, status, detail));
    }

    private String purge() {
        int healthDays = settings.getInt("retention.healthDays");
        int alarmDays = settings.getInt("retention.alarmDays");
        int h = jdbc.update("delete from equipment.health_sample where ts < now() - make_interval(days => ?)",
                healthDays);
        int a = jdbc.update("delete from equipment.threshold_alarm where ts < now() - make_interval(days => ?)",
                alarmDays);
        int n = jdbc.update("delete from equipment.notification where ts < now() - make_interval(days => ?)",
                alarmDays);
        int j = jdbc.update("delete from equipment.job_run where started_at < now() - make_interval(days => 90)");
        return "deleted health_sample=" + h + " threshold_alarm=" + a + " notification=" + n + " job_run=" + j;
    }

    private String summary() {
        Instant to = Instant.now();
        var s = comparison.summary(to.minusSeconds(86_400), to);
        String msg = "Daily summary: " + s.result().fusion().alarms() + " fusion alerts and "
                + s.result().threshold().alarms() + " threshold alarms in the last 24 h.";
        notifications.save(new Notification("FLEET", null, "INFO", msg, "NOT_SENT"));
        return msg;
    }
}
