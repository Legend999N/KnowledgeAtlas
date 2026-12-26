package com.example.knowledgeatlas.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "flashcards")
public class Flashcard {
    @PrimaryKey(autoGenerate = true)
    public int id;
    public int topicId;
    public String userId;
    public String front;
    public String back;
    public float easeFactor;
    public int intervalDays;
    public int repetitions;
    public long nextReviewAt;
    public long lastReviewedAt;

    public Flashcard(int topicId, String userId, String front, String back) {
        this.topicId = topicId;
        this.userId = userId;
        this.front = front;
        this.back = back;
        this.easeFactor = 2.5f;
        this.intervalDays = 0;
        this.repetitions = 0;
        this.nextReviewAt = 0L;
        this.lastReviewedAt = 0L;
    }
}
