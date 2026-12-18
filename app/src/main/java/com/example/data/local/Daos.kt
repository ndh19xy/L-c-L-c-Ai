package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecent(limit: Int): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_items ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memory_items WHERE title LIKE '%' || :query || '%' OR content LIKE '%' || :query || '%' ORDER BY updatedAt DESC")
    fun searchFlow(query: String): Flow<List<MemoryItemEntity>>

    @Query("SELECT * FROM memory_items ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<MemoryItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: MemoryItemEntity): Long

    @Update
    suspend fun update(entity: MemoryItemEntity)

    @Query("DELETE FROM memory_items WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory_items")
    suspend fun clearAll()
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY importedAt DESC")
    fun observeDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents ORDER BY importedAt DESC")
    suspend fun getAllDocumentsOnce(): List<DocumentEntity>

    @Query("SELECT * FROM document_chunks")
    suspend fun getAllChunksOnce(): List<DocumentChunkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: DocumentEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChunks(chunks: List<DocumentChunkEntity>)

    @Query("DELETE FROM document_chunks WHERE documentId = :docId")
    suspend fun deleteChunksByDocument(docId: Long)

    @Query("DELETE FROM documents WHERE id = :docId")
    suspend fun deleteDocumentById(docId: Long)

    @Query("DELETE FROM document_chunks")
    suspend fun clearChunks()

    @Query("DELETE FROM documents")
    suspend fun clearDocuments()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM robot_tasks ORDER BY isCompleted ASC, createdAt DESC")
    fun observeAll(): Flow<List<RobotTaskEntity>>

    @Query("SELECT * FROM robot_tasks ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<RobotTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: RobotTaskEntity): Long

    @Update
    suspend fun update(entity: RobotTaskEntity)

    @Query("DELETE FROM robot_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM robot_tasks")
    suspend fun clearAll()
}

@Dao
interface OfflineModelDao {
    @Query("SELECT * FROM offline_models")
    fun observeAll(): Flow<List<OfflineModelEntity>>

    @Query("SELECT * FROM offline_models")
    suspend fun getAllOnce(): List<OfflineModelEntity>

    @Query("SELECT * FROM offline_models WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): OfflineModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: OfflineModelEntity)

    @Query("DELETE FROM offline_models WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SystemLogDao {
    @Query("SELECT * FROM system_logs ORDER BY timestamp DESC LIMIT 200")
    fun observeLatest(): Flow<List<SystemLogEntity>>

    @Query("SELECT * FROM system_logs ORDER BY timestamp DESC LIMIT 200")
    suspend fun getLatestOnce(): List<SystemLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SystemLogEntity)

    @Query("DELETE FROM system_logs")
    suspend fun clearAll()
}

@Dao
interface AgentProjectDao {
    @Query("SELECT * FROM agent_projects ORDER BY CASE status WHEN 'ACTIVE' THEN 0 WHEN 'PAUSED' THEN 1 ELSE 2 END, priority ASC, lastActivityAt DESC")
    fun observeAll(): Flow<List<AgentProjectEntity>>

    @Query("SELECT * FROM agent_projects ORDER BY lastActivityAt DESC")
    suspend fun getAllOnce(): List<AgentProjectEntity>

    @Query("SELECT * FROM agent_projects WHERE status = 'ACTIVE' ORDER BY priority ASC, lastActivityAt DESC")
    suspend fun getActiveOnce(): List<AgentProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AgentProjectEntity): Long

    @Update
    suspend fun update(entity: AgentProjectEntity)

    @Query("DELETE FROM agent_projects WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM agent_projects")
    suspend fun clearAll()
}

@Dao
interface AgentInsightDao {
    @Query("SELECT * FROM agent_insights WHERE isDismissed = 0 ORDER BY isRead ASC, priority ASC, createdAt DESC LIMIT 60")
    fun observeActive(): Flow<List<AgentInsightEntity>>

    @Query("SELECT * FROM agent_insights WHERE isDismissed = 0 ORDER BY createdAt DESC LIMIT 60")
    suspend fun getActiveOnce(): List<AgentInsightEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AgentInsightEntity): Long

    @Update
    suspend fun update(entity: AgentInsightEntity)

    @Query("UPDATE agent_insights SET isRead = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE agent_insights SET isRead = 1 WHERE isDismissed = 0")
    suspend fun markAllRead()

    @Query("UPDATE agent_insights SET isDismissed = 1 WHERE id = :id")
    suspend fun dismissById(id: Long)

    @Query("DELETE FROM agent_insights")
    suspend fun clearAll()
}

@Dao
interface AgentSkillDao {
    @Query("SELECT * FROM agent_skills ORDER BY isBuiltIn DESC, runCount DESC, createdAt DESC")
    fun observeAll(): Flow<List<AgentSkillEntity>>

    @Query("SELECT * FROM agent_skills ORDER BY runCount DESC, createdAt DESC")
    suspend fun getAllOnce(): List<AgentSkillEntity>

    @Query("SELECT * FROM agent_skills WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AgentSkillEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AgentSkillEntity): Long

    @Update
    suspend fun update(entity: AgentSkillEntity)

    @Query("DELETE FROM agent_skills WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM agent_skills")
    suspend fun clearAll()
}

@Dao
interface AgentTaskRunDao {
    @Query("SELECT * FROM agent_task_runs ORDER BY updatedAt DESC LIMIT 40")
    fun observeLatest(): Flow<List<AgentTaskRunEntity>>

    @Query("SELECT * FROM agent_task_runs WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AgentTaskRunEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: AgentTaskRunEntity): Long

    @Update
    suspend fun update(entity: AgentTaskRunEntity)

    @Query("DELETE FROM agent_task_runs WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM agent_task_runs")
    suspend fun clearAll()
}
