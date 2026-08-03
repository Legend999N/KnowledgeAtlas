package com.example.knowledgeatlas.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "topics")
public class Topic {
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
    public int progress; // Added progress field
    public String localFiles; // Paths to local files (PDF/Images) separated by |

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
    }
}