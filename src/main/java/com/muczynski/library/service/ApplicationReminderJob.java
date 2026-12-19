/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Once each morning, tell librarians about card applications that still need a decision.
 * The clock is America/New_York, so daylight-saving shifts stay on 8:00am local time.
 */
@Component
public class ApplicationReminderJob {

    public static final String ZONE = "America/New_York";

    public static final String DAILY_CRON = "0 0 8 * * *";

    private static final Logger logger = LoggerFactory.getLogger(ApplicationReminderJob.class);

    private final ApplicationEmailService applicationEmailService;

    public ApplicationReminderJob(ApplicationEmailService applicationEmailService) {
        this.applicationEmailService = applicationEmailService;
    }

    @Scheduled(cron = DAILY_CRON, zone = ZONE)
    public void remind() {
        try {
            applicationEmailService.remindApprovers();
        } catch (RuntimeException ex) {
            logger.error("Application approval reminder failed", ex);
        }
    }
}
