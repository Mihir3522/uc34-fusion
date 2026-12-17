package com.amnex.uc34.equipment.jobs;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/** Cron triggers (server time zone). The same jobs can be started by hand from the Administration Console. */
@Configuration
@EnableScheduling
public class JobSchedule {
    private final JobService jobs;

    public JobSchedule(JobService jobs) {
        this.jobs = jobs;
    }

    @Scheduled(cron = "${uc34.jobs.retention-cron:0 0 2 * * *}")
    public void retention() {
        jobs.run("retention-purge", "schedule");
    }

    @Scheduled(cron = "${uc34.jobs.summary-cron:0 0 8 * * *}")
    public void summary() {
        jobs.run("daily-summary", "schedule");
    }
}
