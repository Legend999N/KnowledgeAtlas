package com.example.knowledgeatlas.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "topics")
public class Topic {
    public static final String PRIORITY_NONE = "none";
    public static final String PRIORITY_RECOMMENDED = "recommended";
    public static final String PRIORITY_ALTERNATIVE = "alternative";
    public static final String PRIORITY_OPTIONAL = "optional";

    @PrimaryKey(autoGenerate = true)
    public int id;
    public String title;
    public String description;
    public String notes;
    public String resources;
    public int categoryId;
    public Integer parentTopicId; // Null for root topics
    public String userId;
    public boolean isFavorite;
    public boolean isCompleted;
    public int progress;
    public String localFiles; // JSON array of attachment paths (legacy | supported)
    public String priority; // none, recommended, alternative, optional
    public int orderIndex; // Display order for roadmap layouts
    public int studyMinutes; // Accumulated focus-timer minutes

    public Topic(String title, String description, String notes, String resources, int categoryId, Integer parentTopicId, String userId) {
        this.title = title;
        this.description = description;
        this.notes = notes;
        this.resources = resources;
        this.categoryId = categoryId;
        this.parentTopicId = parentTopicId;
        this.userId = userId;
        this.isFavorite = false;
        this.isCompleted = false;
        this.progress = 0;
        this.priority = PRIORITY_NONE;
        this.orderIndex = 0;
        this.studyMinutes = 0;
    }
}