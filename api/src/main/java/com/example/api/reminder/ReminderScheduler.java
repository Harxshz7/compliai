package com.example.api.reminder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Daily reminder run at midnight Asia/Kolkata. The planner is idempotent, so a
 * restart, a manual run or a second instance cannot duplicate reminders.
 */
@Service
public class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);

    private final ReminderPlanner planner;

    public ReminderScheduler(ReminderPlanner planner) {
        this.planner = planner;
    }

    @Scheduled(cron = "${app.reminders.cron:0 0 0 * * *}", zone = "Asia/Kolkata")
    public void runDaily() {
        planner.runForAllTenants().forEach(result -> log.info(
                "Reminders for tenant {} as of {}: {} sources, {} created, {} removed",
                result.tenantId(), result.asOf(), result.sources(), result.created(), result.removed()));
    }
}
