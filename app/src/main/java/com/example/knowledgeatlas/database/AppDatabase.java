package com.example.knowledgeatlas.database;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.knowledgeatlas.models.Category;
import com.example.knowledgeatlas.models.Flashcard;
import com.example.knowledgeatlas.models.QuizQuestion;
import com.example.knowledgeatlas.models.Topic;

@Database(entities = {Topic.class, Category.class, Flashcard.class, QuizQuestion.class}, version = 8)
public abstract class AppDatabase extends RoomDatabase {
    private static AppDatabase instance;

    static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE topics ADD COLUMN localFiles TEXT");
        }
    };

    static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE topics ADD COLUMN priority TEXT DEFAULT 'none'");
            db.execSQL("ALTER TABLE topics ADD COLUMN orderIndex INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE topics ADD COLUMN studyMinutes INTEGER NOT NULL DEFAULT 0");
        }
    };

    static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `flashcards` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`topicId` INTEGER NOT NULL, "
                    + "`userId` TEXT, "
                    + "`front` TEXT, "
                    + "`back` TEXT, "
                    + "`easeFactor` REAL NOT NULL, "
                    + "`intervalDays` INTEGER NOT NULL, "
                    + "`repetitions` INTEGER NOT NULL, "
                    + "`nextReviewAt` INTEGER NOT NULL, "
                    + "`lastReviewedAt` INTEGER NOT NULL)");
        }
    };

    static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `quiz_questions` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`topicId` INTEGER NOT NULL, "
                    + "`userId` TEXT, "
                    + "`question` TEXT, "
                    + "`optionsEncoded` TEXT, "
                    + "`correctIndex` INTEGER NOT NULL, "
                    + "`explanation` TEXT)");
        }
    };

    public abstract TopicDao topicDao();
    public abstract FlashcardDao flashcardDao();
    public abstract QuizDao quizDao();

    public static synchronized AppDatabase getInstance(Context context) {
        if (instance == null && context != null) {
            instance = Room.databaseBuilder(context.getApplicationContext(),
                    AppDatabase.class, "knowledge_atlas_db")
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                    .build();
        }
        return instance;
    }
}