package com.example.knowledgeatlas;

import com.example.knowledgeatlas.models.Flashcard;
import com.example.knowledgeatlas.models.Topic;
import com.example.knowledgeatlas.utils.FlashcardScheduler;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class FlashcardSchedulerTest {

    @Test
    public void applyRating_followsSm2LiteProgression() {
        long now = 1_000_000_000L;
        Flashcard card = new Flashcard(1, "u1", "What is DNS?", "Maps domain names to IP addresses.");

        FlashcardScheduler.applyRating(card, FlashcardScheduler.RATING_GOOD, now);
        assertEquals(1, card.repetitions);
        assertEquals(1, card.intervalDays);
        assertEquals(now + FlashcardScheduler.MILLIS_PER_DAY, card.nextReviewAt);

        FlashcardScheduler.applyRating(card, FlashcardScheduler.RATING_GOOD, now);
        assertEquals(2, card.repetitions);
        assertEquals(6, card.intervalDays);

        FlashcardScheduler.applyRating(card, FlashcardScheduler.RATING_GOOD, now);
        assertEquals(3, card.repetitions);
        assertEquals(15, card.intervalDays);

        FlashcardScheduler.applyRating(card, FlashcardScheduler.RATING_AGAIN, now);
        assertEquals(0, card.repetitions);
        assertEquals(0, card.intervalDays);
        assertEquals(now + 10L * FlashcardScheduler.MILLIS_PER_MINUTE, card.nextReviewAt);
        assertTrue(card.easeFactor < 2.5f);
    }

    @Test
    public void generateStarterCards_createsFromDescriptionChildrenAndNotesWithoutDuplicates() {
        Topic topic = new Topic(
                "HTTP",
                "Stateless application protocol for the web.",
                "- [ ] Status codes: 2xx success, 4xx client error, 5xx server error\n- Methods: GET, POST, PUT, DELETE",
                "",
                1,
                null,
                "u1"
        );
        topic.id = 10;
        Topic child = new Topic("Headers", "", "", "", 1, 10, "u1");
        Flashcard existing = new Flashcard(10, "u1", "what is http?", "Already saved.");

        List<Flashcard> generated = FlashcardScheduler.generateStarterCards(
                topic,
                "u1",
                Collections.singletonList(child),
                Collections.singletonList(existing)
        );
        // Should skip duplicate "What is HTTP?", create subtopic card + 2 note cards
        assertEquals(3, generated.size());
        assertEquals("What are the subtopics under HTTP?", generated.get(0).front);
        assertEquals("Status codes", generated.get(1).front);
        assertEquals("Methods", generated.get(2).front);
    }
}
