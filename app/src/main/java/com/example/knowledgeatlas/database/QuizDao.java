package com.example.knowledgeatlas.database;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.knowledgeatlas.models.QuizQuestion;

import java.util.List;

@Dao
public interface QuizDao {
    @Insert
    long insertQuestion(QuizQuestion question);

    @Update
    void updateQuestion(QuizQuestion question);

    @Delete
    void deleteQuestion(QuizQuestion question);

    @Query("SELECT * FROM quiz_questions WHERE topicId = :topicId AND userId = :userId ORDER BY id ASC")
    List<QuizQuestion> getQuestionsForTopic(int topicId, String userId);

    @Query("SELECT * FROM quiz_questions WHERE userId = :userId ORDER BY id ASC")
    List<QuizQuestion> getAllQuestions(String userId);

    @Query("DELETE FROM quiz_questions WHERE topicId = :topicId AND userId = :userId")
    void deleteQuestionsForTopic(int topicId, String userId);

    @Query("DELETE FROM quiz_questions WHERE userId = :userId")
    void deleteAllForUser(String userId);
}
