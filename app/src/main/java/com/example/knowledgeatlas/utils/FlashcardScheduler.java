package com.example.knowledgeatlas.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.knowledgeatlas.models.Flashcard;
import com.example.knowledgeatlas.models.Topic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Pure Java SM-2 lite spaced repetition scheduler and starter flashcard generator.
 */
public final class FlashcardScheduler {

    public static final int RATING_AGAIN = 0;
    public static final int RATING_HARD = 1;
    public static final int RATING_GOOD = 2;
    public static final int RATING_EASY = 3;

    public static final long MILLIS_PER_MINUTE = 60L * 1000L;
    public static final long MILLIS_PER_DAY = 24L * 60L * 60L * 1000L;

    private static final float MIN_EASE = 1.3f;
    private static final float MAX_EASE = 3.2f;

    private FlashcardScheduler() {}

    @NonNull
    public static ScheduleResult preview(@NonNull Flashcard card, int rating, long nowMillis) {
        float ease = card.easeFactor <= 0f ? 2.5f : card.easeFactor;
        int reps = Math.max(0, card.repetitions);
        int intervalDays = Math.max(0, card.intervalDays);

        switch (rating) {
            case RATING_AGAIN:
                return new ScheduleResult(
                        Math.max(MIN_EASE, ease - 0.2f),
                        0,
                        0,
                        nowMillis + 10L * MILLIS_PER_MINUTE,
                        "10m"
                );
            case RATING_HARD: {
                int nextDays = reps == 0 ? 1 : Math.max(1, Math.round(intervalDays * 1.2f));
                return new ScheduleResult(
                        Math.max(MIN_EASE, ease - 0.15f),
                        nextDays,
                        reps + 1,
                        nowMillis + nextDays * MILLIS_PER_DAY,
                        nextDays + "d"
                );
            }
            case RATING_EASY: {
                int nextDays;
                if (reps == 0) {
                    nextDays = 4;
                } else if (reps == 1) {
                    nextDays = 10;
                } else {
                    nextDays = Math.max(intervalDays + 2, Math.round(intervalDays * ease * 1.3f));
                }
                return new ScheduleResult(
                        Math.min(MAX_EASE, ease + 0.15f),
                        nextDays,
                        reps + 1,
                        nowMillis + nextDays * MILLIS_PER_DAY,
                        nextDays + "d"
                );
            }
            case RATING_GOOD:
            default: {
                int nextDays;
                if (reps == 0) {
                    nextDays = 1;
                } else if (reps == 1) {
                    nextDays = 6;
                } else {
                    nextDays = Math.max(intervalDays + 1, Math.round(intervalDays * ease));
                }
                return new ScheduleResult(
                        ease,
                        nextDays,
                        reps + 1,
                        nowMillis + nextDays * MILLIS_PER_DAY,
                        nextDays + "d"
                );
            }
        }
    }

    public static void applyRating(@NonNull Flashcard card, int rating, long nowMillis) {
        ScheduleResult next = preview(card, rating, nowMillis);
        card.easeFactor = next.easeFactor;
        card.intervalDays = next.intervalDays;
        card.repetitions = next.repetitions;
        card.nextReviewAt = next.nextReviewAt;
        card.lastReviewedAt = nowMillis;
    }

    @NonNull
    public static List<Flashcard> generateStarterCards(
            @NonNull Topic topic,
            @NonNull String userId,
            @Nullable List<Topic> childTopics,
            @Nullable List<Flashcard> existingCards
    ) {
        Set<String> existingFronts = new HashSet<>();
        if (existingCards != null) {
            for (Flashcard c : existingCards) {
                if (c.front != null) {
                    existingFronts.add(c.front.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        List<Flashcard> created = new ArrayList<>();
        String title = topic.title != null ? topic.title.trim() : "this topic";

        String desc = topic.description != null ? topic.description.trim() : "";
        if (!desc.isEmpty()) {
            addIfNew(created, existingFronts, topic.id, userId, "What is " + title + "?", desc);
        }

        if (childTopics != null && !childTopics.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < childTopics.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(childTopics.get(i).title);
            }
            addIfNew(
                    created,
                    existingFronts,
                    topic.id,
                    userId,
                    "What are the subtopics under " + title + "?",
                    sb.toString()
            );
        }

        if (topic.notes != null && !topic.notes.trim().isEmpty()) {
            List<NotesMarkdownUtils.NoteBlock> blocks = NotesMarkdownUtils.parseNotes(topic.notes);
            int generatedFromNotes = 0;
            for (NotesMarkdownUtils.NoteBlock block : blocks) {
                if (generatedFromNotes >= 5) break;
                if (block.type != NotesMarkdownUtils.NoteBlock.Type.CHECKLIST
                        && block.type != NotesMarkdownUtils.NoteBlock.Type.BULLET) {
                    continue;
                }
                String text = block.text.trim();
                if (text.length() < 5) continue;
                int colonIdx = text.indexOf(':');
                if (colonIdx > 2 && colonIdx < text.length() - 3) {
                    String q = text.substring(0, colonIdx).trim();
                    String a = text.substring(colonIdx + 1).trim();
                    addIfNew(created, existingFronts, topic.id, userId, q, a);
                } else {
                    addIfNew(created, existingFronts, topic.id, userId, "Key point from " + title + ": explain \"" + text + "\"", "Review notes for " + title + " to recall details.");
                }
                generatedFromNotes++;
            }
        }

        return created;
    }

    private static void addIfNew(
            @NonNull List<Flashcard> target,
            @NonNull Set<String> seen,
            int topicId,
            @NonNull String userId,
            @NonNull String front,
            @NonNull String back
    ) {
        String key = front.trim().toLowerCase(Locale.ROOT);
        if (!key.isEmpty() && seen.add(key)) {
            target.add(new Flashcard(topicId, userId, front.trim(), back.trim()));
        }
    }

    public static final class ScheduleResult {
        public final float easeFactor;
        public final int intervalDays;
        public final int repetitions;
        public final long nextReviewAt;
        public final String label;

        ScheduleResult(float easeFactor, int intervalDays, int repetitions, long nextReviewAt, String label) {
            this.easeFactor = easeFactor;
            this.intervalDays = intervalDays;
            this.repetitions = repetitions;
            this.nextReviewAt = nextReviewAt;
            this.label = label;
        }
    }
}
