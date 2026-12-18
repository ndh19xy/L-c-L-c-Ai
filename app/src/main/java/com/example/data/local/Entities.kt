package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sender: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val engineLabel: String = "",
    val latencyMs: Long = 0L,
    val toolUsed: String? = null
)

@Entity(
    tableName = "memory_items",
    indices = [Index(value = ["category"]), Index(value = ["title"])]
)
data class MemoryItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val category: String,
    val title: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val chunkCount: Int,
    val importedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_chunks",
    indices = [Index(value = ["documentId"])]
)
data class DocumentChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val documentTitle: String,
    val chunkIndex: Int,
    val content: String
)

@Entity(tableName = "robot_tasks")
data class RobotTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String = "",
    val dueAtMillis: Long? = null,
    val isCompleted: Boolean = false,
    val isReminderScheduled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_models")
data class OfflineModelEntity(
    @PrimaryKey val id: String,
    val state: String,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val localPath: String? = null,
    val verifiedChecksum: String? = null,
    val lastBenchmarkTokensPerSec: Float? = null,
    val errorMessage: String? = null
)

@Entity(tableName = "system_logs")
data class SystemLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val level: String, // INFO, WARN, ERROR, TOOL
    val category: String,
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_projects",
    indices = [Index(value = ["status"]), Index(value = ["name"])]
)
data class AgentProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val summary: String = "",
    val status: String = "ACTIVE", // ACTIVE, PAUSED, COMPLETED
    val priority: Int = 2,
    val progressPercent: Int = 0,
    val nextMilestone: String = "",
    val deadlineAtMillis: Long? = null,
    val tagsCsv: String = "",
    val lastActivityAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_insights",
    indices = [Index(value = ["type"]), Index(value = ["isDismissed"])]
)
data class AgentInsightEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val priority: Int = 2,
    val title: String,
    val summary: String,
    val rationale: String = "",
    val suggestedActionLabel: String = "",
    val suggestedActionType: String = "NONE",
    val suggestedActionPayload: String = "",
    val sourceTagsCsv: String = "",
    val isRead: Boolean = false,
    val isDismissed: Boolean = false,
    val isActionExecuted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_skills",
    indices = [Index(value = ["name"])]
)
data class AgentSkillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val triggerKeywords: String = "",
    val stepsJson: String = "[]",
    val skillCategory: String = "WORKFLOW", // WORKFLOW, ZALO_INTEL, BRIEFING, SANDBOX
    val isBuiltIn: Boolean = false,
    val runCount: Int = 0,
    val lastRunAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_task_runs",
    indices = [Index(value = ["status"]), Index(value = ["updatedAt"])]
)
data class AgentTaskRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val userPrompt: String,
    val status: String = "QUEUED", // QUEUED, PLANNING, READING, SEARCHING, EXECUTING, WAITING_APPROVAL, PAUSED, SUCCESS, FAILED, CANCELLED
    val currentStage: String = "",
    val progressPercent: Int = 0,
    val outputSummary: String = "",
    val approvalActionLabel: String = "",
    val approvalPayload: String = "",
    val supplementalNote: String = "",
    val engineUsed: String = "",
    val requiresApproval: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
