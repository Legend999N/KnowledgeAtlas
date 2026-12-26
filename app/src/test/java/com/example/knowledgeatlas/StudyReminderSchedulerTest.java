package com.example.knowledgeatlas;

import com.example.knowledgeatlas.utils.StudyReminderScheduler;

import org.junit.Test;

import java.util.Calendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class StudyReminderSchedulerTest {

    @Test
    public void computeInitialDelayMs_picksSameDayWhenFutureAndNextDayWhenPast() {
        Calendar base = Calendar.getInstance();
        base.set(2026, Calendar.MAY, 10, 14, 0, 0);
        base.set(Calendar.MILLISECOND, 0);
        long now = base.getTimeInMillis();

        long futureDelay = StudyReminderScheduler.computeInitialDelayMs(now, 20, 0);
        assertEquals(6L * 60L * 60L * 1000L, futureDelay);

        long pastDelay = StudyReminderScheduler.computeInitialDelayMs(now, 9, 0);
        assertEquals(19L * 60L * 60L * 1000L, pastDelay);

        long exactNowDelay = StudyReminderScheduler.computeInitialDelayMs(now, 14, 0);
        assertTrue(exactNowDelay >= 23L * 60L * 60L * 1000L);
    }

    @Test
    public void formatTimeLabel_formats12HourClockCleanly() {
        assertEquals("12:00 AM", StudyReminderScheduler.formatTimeLabel(0, 0));
        assertEquals("9:05 AM", StudyReminderScheduler.formatTimeLabel(9, 5));
        assertEquals("12:30 PM", StudyReminderScheduler.formatTimeLabel(12, 30));
        assertEquals("8:00 PM", StudyReminderScheduler.formatTimeLabel(20, 0));
    }

    @Test
    public void shouldSkipReminder_respectsSettingAndStudyState() {
        assertEquals(true, StudyReminderScheduler.shouldSkipReminder(true, true));
        assertEquals(false, StudyReminderScheduler.shouldSkipReminder(true, false));
        assertEquals(false, StudyReminderScheduler.shouldSkipReminder(false, true));
        assertEquals(false, StudyReminderScheduler.shouldSkipReminder(false, false));
    }
}
