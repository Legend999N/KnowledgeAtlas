package com.example.knowledgeatlas.database;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.example.knowledgeatlas.models.Category;
import com.example.knowledgeatlas.models.Topic;

import java.util.List;

@Dao
public interface TopicDao {
    @Insert
    void insertTopic(Topic topic);

    @Update
    void updateTopic(Topic topic);

    @Delete
    void deleteTopic(Topic topic);

    @Query("SELECT * FROM topics WHERE userId = :userId")
    List<Topic> getAllTopics(String userId);

    @Query("SELECT * FROM topics WHERE id = :topicId AND userId = :userId LIMIT 1")
    Topic getTopicById(int topicId, String userId);

    @Query("SELECT * FROM topics WHERE categoryId = :categoryId AND userId = :userId")
    List<Topic> getTopicsByCategory(int categoryId, String userId);

    @Query("SELECT * FROM topics WHERE parentTopicId = :parentId AND userId = :userId")
    List<Topic> getChildTopics(int parentId, String userId);

    @Query("SELECT * FROM topics WHERE isFavorite = 1 AND userId = :userId")
    List<Topic> getFavoriteTopics(String userId);

    @Insert
    void insertCategory(Category category);

    @Query("SELECT * FROM categories WHERE userId = :userId")
    List<Category> getAllCategories(String userId);
}