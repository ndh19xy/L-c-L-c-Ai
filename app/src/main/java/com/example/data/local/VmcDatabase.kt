package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChatMessageEntity::class,
        MemoryItemEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        RobotTaskEntity::class,
        OfflineModelEntity::class,
        SystemLogEntity::class,
        AgentProjectEntity::class,
        AgentInsightEntity::class,
        AgentSkillEntity::class,
        AgentTaskRunEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class VmcDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun memoryDao(): MemoryDao
    abstract fun documentDao(): DocumentDao
    abstract fun taskDao(): TaskDao
    abstract fun offlineModelDao(): OfflineModelDao
    abstract fun systemLogDao(): SystemLogDao
    abstract fun agentProjectDao(): AgentProjectDao
    abstract fun agentInsightDao(): AgentInsightDao
    abstract fun agentSkillDao(): AgentSkillDao
    abstract fun agentTaskRunDao(): AgentTaskRunDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                createV2Tables(db)
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                createV3Tables(db)
            }
        }

        val MIGRATION_1_3 = object : Migration(1, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                createV2Tables(db)
                createV3Tables(db)
            }
        }

        private fun createV2Tables(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `agent_projects` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `summary` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `priority` INTEGER NOT NULL,
                    `progressPercent` INTEGER NOT NULL,
                    `nextMilestone` TEXT NOT NULL,
                    `deadlineAtMillis` INTEGER,
                    `tagsCsv` TEXT NOT NULL,
                    `lastActivityAt` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_projects_status` ON `agent_projects` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_projects_name` ON `agent_projects` (`name`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `agent_insights` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `type` TEXT NOT NULL,
                    `priority` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `summary` TEXT NOT NULL,
                    `rationale` TEXT NOT NULL,
                    `suggestedActionLabel` TEXT NOT NULL,
                    `suggestedActionType` TEXT NOT NULL,
                    `suggestedActionPayload` TEXT NOT NULL,
                    `sourceTagsCsv` TEXT NOT NULL,
                    `isRead` INTEGER NOT NULL,
                    `isDismissed` INTEGER NOT NULL,
                    `isActionExecuted` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_insights_type` ON `agent_insights` (`type`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_insights_isDismissed` ON `agent_insights` (`isDismissed`)")
        }

        private fun createV3Tables(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `agent_skills` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `name` TEXT NOT NULL,
                    `description` TEXT NOT NULL,
                    `triggerKeywords` TEXT NOT NULL,
                    `stepsJson` TEXT NOT NULL,
                    `skillCategory` TEXT NOT NULL,
                    `isBuiltIn` INTEGER NOT NULL,
                    `runCount` INTEGER NOT NULL,
                    `lastRunAt` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_skills_name` ON `agent_skills` (`name`)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `agent_task_runs` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `userPrompt` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `currentStage` TEXT NOT NULL,
                    `progressPercent` INTEGER NOT NULL,
                    `outputSummary` TEXT NOT NULL,
                    `approvalActionLabel` TEXT NOT NULL,
                    `approvalPayload` TEXT NOT NULL,
                    `supplementalNote` TEXT NOT NULL,
                    `engineUsed` TEXT NOT NULL,
                    `requiresApproval` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_task_runs_status` ON `agent_task_runs` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_agent_task_runs_updatedAt` ON `agent_task_runs` (`updatedAt`)")
        }

        @Volatile
        private var INSTANCE: VmcDatabase? = null

        fun getInstance(context: Context): VmcDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VmcDatabase::class.java,
                    "vmc_ai_robot.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_1_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
