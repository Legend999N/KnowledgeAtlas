package com.example.knowledgeatlas.models;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "categories")
public class Category {
    @PrimaryKey(autoGenerate = true)
    public int id;
    public String name;
    public String icon;
    public int topicCount;
    public int progress;
    public String userId;

    public Category(String name, String icon, int topicCount, int progress, String userId) {
        this.name = name;
        this.icon = icon;
        this.topicCount = topicCount;
        this.progress = progress;
        this.userId = userId;
    }
}