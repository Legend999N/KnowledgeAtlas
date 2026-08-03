package com.example.knowledgeatlas.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

import com.example.knowledgeatlas.models.Category;
import com.example.knowledgeatlas.models.Topic;

@Database(entities = {Topic.class, Category.class}, version = 5)
public abstract class AppDatabase extends RoomDatabase {
    private static AppDatabase instance;

    public abstract TopicDao topicDao();

    public static synchronized AppDatabase getInstance(Context context) {
        if (instance == null && context != null) {
            instance = Room.databaseBuilder(context.getApplicationContext(),
                    AppDatabase.class, "knowledge_atlas_db")
                    .fallbackToDestructiveMigration()
                    .build();
        }
        return instance;
    }
}