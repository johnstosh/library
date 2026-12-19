/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ApplicationReminderJobTest {

    @Mock
    private ApplicationEmailService applicationEmailService;

    @Test
    void runsAt8amEasternEveryDay() {
        CronExpression cron = CronExpression.parse(ApplicationReminderJob.DAILY_CRON);
        ZoneId zone = ZoneId.of(ApplicationReminderJob.ZONE);
        ZonedDateTime before = ZonedDateTime.of(2026, 12, 19, 7, 59, 0, 0, zone);
        ZonedDateTime run = cron.next(before);
        assertEquals(ZonedDateTime.of(2026, 12, 19, 8, 0, 0, 0, zone), run);
        assertEquals(LocalDate.of(2026, 12, 20), cron.next(run).toLocalDate());
        assertEquals(8, cron.next(run).getHour());
    }

    @Test
    void mailFailureStaysInsideTheJob() {
        doThrow(new RuntimeException("smtp down")).when(applicationEmailService).remindApprovers();
        ApplicationReminderJob job = new ApplicationReminderJob(applicationEmailService);
        assertDoesNotThrow(job::remind);
        verify(applicationEmailService).remindApprovers();
    }
}
