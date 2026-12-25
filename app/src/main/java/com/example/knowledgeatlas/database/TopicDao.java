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
    long insertTopic(Topic topic);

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

    @Query("UPDATE topics SET parentTopicId = :newParentId WHERE parentTopicId = :deletedTopicId AND userId = :userId")
    void reparentChildren(int deletedTopicId, Integer newParentId, String userId);

    @Query("SELECT localFiles FROM topics WHERE id != :excludedTopicId AND localFiles IS NOT NULL AND localFiles != ''")
    List<String> getOtherTopicLocalFiles(int excludedTopicId);

    @Query("SELECT localFiles FROM topics WHERE userId != :userId AND localFiles IS NOT NULL AND localFiles != ''")
    List<String> getOtherUsersLocalFiles(String userId);

    @Insert
    void insertCategory(Category category);

    @Query("SELECT * FROM categories WHERE userId = :userId")
    List<Category> getAllCategories(String userId);
}