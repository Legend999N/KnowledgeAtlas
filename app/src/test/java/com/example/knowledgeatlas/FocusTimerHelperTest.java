package com.example.knowledgeatlas;

import com.example.knowledgeatlas.utils.FocusTimerHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FocusTimerHelperTest {

    @Test
    public void formatTime_roundsUpPartialSecondsCleanly() {
        assertEquals("25:00", FocusTimerHelper.formatTime(FocusTimerHelper.FOCUS_DURATION_MS));
        assertEquals("05:00", FocusTimerHelper.formatTime(FocusTimerHelper.BREAK_DURATION_MS));
        assertEquals("00:01", FocusTimerHelper.formatTime(250L));
        assertEquals("00:00", FocusTimerHelper.formatTime(0L));
        assertEquals("00:00", FocusTimerHelper.formatTime(-5000L));
    }

    @Test
    public void elapsedWholeMinutes_andProgressPercent_computeAccurately() {
        long total = FocusTimerHelper.FOCUS_DURATION_MS;
        long remaining = total - (7L * 60_000L + 30_000L);
        assertEquals(7, FocusTimerHelper.elapsedWholeMinutes(total, remaining));
        assertEquals(30, FocusTimerHelper.computeProgressPercent(total, remaining));
        assertEquals(100, FocusTimerHelper.computeProgressPercent(total, 0L));
    }
}
