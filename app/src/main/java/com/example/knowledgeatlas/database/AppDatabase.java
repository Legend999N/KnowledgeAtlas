package com.example.knowledgeatlas.database;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.knowledgeatlas.models.Category;
import com.example.knowledgeatlas.models.Topic;

@Database(entities = {Topic.class, Category.class}, version = 5)
public abstract class AppDatabase extends RoomDatabase {
    private static AppDatabase instance;

    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE topics ADD COLUMN localFiles TEXT");
        }
    };

    public abstract TopicDao topicDao();

    public static synchronized AppDatabase getInstance(Context context) {
        if (instance == null && context != null) {
            instance = Room.databaseBuilder(context.getApplicationContext(),
                    AppDatabase.class, "knowledge_atlas_db")
                    .addMigrations(MIGRATION_4_5)
                    .build();
        }
        return instance;
    }
}