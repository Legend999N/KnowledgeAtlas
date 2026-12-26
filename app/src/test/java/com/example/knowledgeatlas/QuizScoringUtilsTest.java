package com.example.knowledgeatlas;

import com.example.knowledgeatlas.utils.QuizScoringUtils;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class QuizScoringUtilsTest {

    @Test
    public void encodeDecodeOptions_preservesBackslashesQuotesPipesAndNewlines() {
        List<String> raw = Arrays.asList(
                "A | B",
                "Line 1\nLine 2",
                "C:\\path\\to\\file",
                "\"Quoted\""
        );
        String encoded = QuizScoringUtils.encodeOptions(raw);
        List<String> decoded = QuizScoringUtils.decodeOptions(encoded);
        assertEquals(raw, decoded);
    }

    @Test
    public void masteryThreshold_checks80PercentAccurately() {
        assertEquals(0, QuizScoringUtils.scorePercent(0, 0));
        assertFalse(QuizScoringUtils.shouldOfferMastery(0, 0));
        assertEquals(75, QuizScoringUtils.scorePercent(3, 4));
        assertFalse(QuizScoringUtils.shouldOfferMastery(3, 4));
        assertEquals(80, QuizScoringUtils.scorePercent(4, 5));
        assertTrue(QuizScoringUtils.shouldOfferMastery(4, 5));
        assertEquals(100, QuizScoringUtils.scorePercent(3, 3));
        assertTrue(QuizScoringUtils.shouldOfferMastery(3, 3));
    }
}
