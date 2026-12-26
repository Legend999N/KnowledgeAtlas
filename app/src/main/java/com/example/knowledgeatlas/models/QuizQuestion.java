package com.example.knowledgeatlas.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "quiz_questions")
public class QuizQuestion {
    @PrimaryKey(autoGenerate = true)
    public int id;
    public int topicId;
    public String userId;
    public String question;
    public String optionsEncoded; // Escaped newline-delimited list of 2..4 options
    public int correctIndex;
    public String explanation;

    public QuizQuestion(int topicId, String userId, String question, String optionsEncoded, int correctIndex, String explanation) {
        this.topicId = topicId;
        this.userId = userId;
        this.question = question;
        this.optionsEncoded = optionsEncoded;
        this.correctIndex = correctIndex;
        this.explanation = explanation != null ? explanation : "";
    }
}
