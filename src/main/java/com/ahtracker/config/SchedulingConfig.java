package com.ahtracker.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Turns on the @Scheduled jobs (price ingest, item-name backfill).
 *
 * On by default. Tests set {@code ahtracker.scheduling.enabled=false} so the jobs
 * don't fire in the middle of a test and change the data it is checking.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "ahtracker.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
