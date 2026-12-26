package com.example.knowledgeatlas.database;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.knowledgeatlas.models.Flashcard;

import java.util.List;

@Dao
public interface FlashcardDao {
    @Insert
    long insertFlashcard(Flashcard card);

    @Update
    void updateFlashcard(Flashcard card);

    @Delete
    void deleteFlashcard(Flashcard card);

    @Query("SELECT * FROM flashcards WHERE topicId = :topicId AND userId = :userId ORDER BY id ASC")
    List<Flashcard> getFlashcardsForTopic(int topicId, String userId);

    @Query("SELECT * FROM flashcards WHERE topicId = :topicId AND userId = :userId AND nextReviewAt <= :now ORDER BY nextReviewAt ASC, id ASC")
    List<Flashcard> getDueFlashcardsForTopic(int topicId, String userId, long now);

    @Query("SELECT * FROM flashcards WHERE userId = :userId ORDER BY nextReviewAt ASC, id ASC")
    List<Flashcard> getAllFlashcards(String userId);

    @Query("SELECT * FROM flashcards WHERE userId = :userId AND nextReviewAt <= :now ORDER BY nextReviewAt ASC, id ASC")
    List<Flashcard> getAllDueFlashcards(String userId, long now);

    @Query("DELETE FROM flashcards WHERE topicId = :topicId AND userId = :userId")
    void deleteFlashcardsForTopic(int topicId, String userId);

    @Query("DELETE FROM flashcards WHERE userId = :userId")
    void deleteAllForUser(String userId);
}
