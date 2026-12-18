package com.example.data.local

import android.content.Context
import android.net.Uri
import com.example.domain.model.RobotConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class BackupManager(
    private val context: Context,
    private val db: VmcDatabase,
    private val prefs: PreferencesRepository
) {
    suspend fun exportBackupToUri(uri: Uri, config: RobotConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val memories = db.memoryDao().getAllOnce()
            val tasks = db.taskDao().getAllOnce()
            val projects = db.agentProjectDao().getAllOnce()
            val skills = db.agentSkillDao().getAllOnce().filter { !it.isBuiltIn }

            val root = JSONObject().apply {
                put("app", "Lạc Lạc AI")
                put("version", 3)
                put("exportedAt", System.currentTimeMillis())
                // Explicitly exclude API keys for security
                put("robotName", config.wake.robotName)
                put("wakePhrase", config.wake.wakePhrase)
                put("eyeThemeId", config.faceCustomization.themeId)
                put("personalityPresetId", config.personality.presetId)
                put("robotPronoun", config.personality.robotPronoun)
                put("userAddress", config.personality.userAddress)
                put("userName", config.personality.userName)
                put("customSystemPrompt", config.personality.customSystemPrompt)

                val memArray = JSONArray()
                memories.forEach { m ->
                    memArray.put(JSONObject().apply {
                        put("category", m.category)
                        put("title", m.title)
                        put("content", m.content)
                        put("createdAt", m.createdAt)
                    })
                }
                put("memories", memArray)

                val taskArray = JSONArray()
                tasks.forEach { t ->
                    taskArray.put(JSONObject().apply {
                        put("title", t.title)
                        put("notes", t.notes)
                        put("dueAtMillis", t.dueAtMillis ?: JSONObject.NULL)
                        put("isCompleted", t.isCompleted)
                        put("createdAt", t.createdAt)
                    })
                }
                put("tasks", taskArray)

                val projArray = JSONArray()
                projects.forEach { p ->
                    projArray.put(JSONObject().apply {
                        put("name", p.name)
                        put("summary", p.summary)
                        put("status", p.status)
                        put("priority", p.priority)
                        put("progressPercent", p.progressPercent)
                        put("nextMilestone", p.nextMilestone)
                        put("tagsCsv", p.tagsCsv)
                    })
                }
                put("projects", projArray)

                val skillArray = JSONArray()
                skills.forEach { s ->
                    skillArray.put(JSONObject().apply {
                        put("name", s.name)
                        put("description", s.description)
                        put("triggerKeywords", s.triggerKeywords)
                        put("stepsJson", s.stepsJson)
                        put("skillCategory", s.skillCategory)
                    })
                }
                put("skills", skillArray)
            }

            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Không thể mở tệp đích để ghi sao lưu")

            "Đã xuất ${memories.size} ghi nhớ, ${tasks.size} công việc, ${projects.size} dự án và ${skills.size} kỹ năng (không kèm API key)."
        }
    }

    suspend fun importBackupFromUri(uri: Uri, currentConfig: RobotConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: error("Không thể đọc tệp sao lưu")

            val root = JSONObject(raw)
            val appId = root.optString("app")
            if (appId != "Lạc Lạc AI" && appId != "VMC AI Robot") {
                error("Tệp không đúng định dạng sao lưu của Lạc Lạc AI")
            }

            val updatedWake = currentConfig.wake.copy(
                robotName = root.optString("robotName", currentConfig.wake.robotName),
                wakePhrase = root.optString("wakePhrase", currentConfig.wake.wakePhrase)
            )
            val updatedFace = currentConfig.faceCustomization.copy(
                themeId = root.optString("eyeThemeId", currentConfig.faceCustomization.themeId)
            )
            val updatedPersonality = currentConfig.personality.copy(
                presetId = root.optString("personalityPresetId", currentConfig.personality.presetId),
                robotPronoun = root.optString("robotPronoun", currentConfig.personality.robotPronoun),
                userAddress = root.optString("userAddress", currentConfig.personality.userAddress),
                userName = root.optString("userName", currentConfig.personality.userName),
                customSystemPrompt = root.optString("customSystemPrompt", currentConfig.personality.customSystemPrompt)
            )
            prefs.updateWake(updatedWake)
            prefs.updateFaceCustomization(updatedFace)
            prefs.updatePersonality(updatedPersonality)

            var importedMemories = 0
            val memArray = root.optJSONArray("memories")
            if (memArray != null) {
                for (i in 0 until memArray.length()) {
                    val obj = memArray.optJSONObject(i) ?: continue
                    db.memoryDao().insert(
                        MemoryItemEntity(
                            category = obj.optString("category", "EXPLICIT"),
                            title = obj.optString("title", "Ghi nhớ"),
                            content = obj.optString("content", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    importedMemories++
                }
            }

            var importedTasks = 0
            val taskArray = root.optJSONArray("tasks")
            if (taskArray != null) {
                for (i in 0 until taskArray.length()) {
                    val obj = taskArray.optJSONObject(i) ?: continue
                    val due = if (obj.isNull("dueAtMillis")) null else obj.optLong("dueAtMillis")
                    db.taskDao().insert(
                        RobotTaskEntity(
                            title = obj.optString("title", "Công việc"),
                            notes = obj.optString("notes", ""),
                            dueAtMillis = due,
                            isCompleted = obj.optBoolean("isCompleted", false),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                    importedTasks++
                }
            }

            var importedProjects = 0
            val projArray = root.optJSONArray("projects")
            if (projArray != null) {
                for (i in 0 until projArray.length()) {
                    val obj = projArray.optJSONObject(i) ?: continue
                    db.agentProjectDao().insert(
                        AgentProjectEntity(
                            name = obj.optString("name", "Dự án"),
                            summary = obj.optString("summary", ""),
                            status = obj.optString("status", "ACTIVE"),
                            priority = obj.optInt("priority", 2),
                            progressPercent = obj.optInt("progressPercent", 0),
                            nextMilestone = obj.optString("nextMilestone", ""),
                            tagsCsv = obj.optString("tagsCsv", "")
                        )
                    )
                    importedProjects++
                }
            }

            var importedSkills = 0
            val skillArray = root.optJSONArray("skills")
            if (skillArray != null) {
                for (i in 0 until skillArray.length()) {
                    val obj = skillArray.optJSONObject(i) ?: continue
                    db.agentSkillDao().insert(
                        AgentSkillEntity(
                            name = obj.optString("name", "Kỹ năng"),
                            description = obj.optString("description", ""),
                            triggerKeywords = obj.optString("triggerKeywords", ""),
                            stepsJson = obj.optString("stepsJson", "[]"),
                            skillCategory = obj.optString("skillCategory", "WORKFLOW"),
                            isBuiltIn = false
                        )
                    )
                    importedSkills++
                }
            }

            "Đã khôi phục $importedMemories ghi nhớ, $importedTasks công việc, $importedProjects dự án và $importedSkills kỹ năng."
        }
    }
}
