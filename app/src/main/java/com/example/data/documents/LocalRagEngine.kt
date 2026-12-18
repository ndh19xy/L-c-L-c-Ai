package com.example.data.documents

import com.example.data.local.DocumentDao
import com.example.data.local.MemoryDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

data class RagSearchResult(
    val memoryContext: String,
    val documentContext: String
)

class LocalRagEngine(
    private val memoryDao: MemoryDao,
    private val documentDao: DocumentDao
) {
    suspend fun retrieveContext(
        query: String,
        includeMemories: Boolean = true,
        includeDocuments: Boolean = true,
        maxMemoryItems: Int = 5,
        maxDocChunks: Int = 4
    ): RagSearchResult = withContext(Dispatchers.Default) {
        val queryTokens = tokenize(query)

        val memCtx = if (includeMemories) {
            val allMem = memoryDao.getAllOnce()
            val scored = allMem.map { item ->
                val text = "${item.title} ${item.content} ${item.category}"
                item to scoreOverlap(queryTokens, tokenize(text))
            }.sortedWith(
                compareByDescending<Pair<com.example.data.local.MemoryItemEntity, Double>> { it.second }
                    .thenByDescending { it.first.updatedAt }
            ).take(maxMemoryItems)
                .filter { it.second > 0.0 || queryTokens.isEmpty() }

            scored.joinToString("\n") { (m, _) ->
                "- [${m.category}] ${m.title}: ${m.content}"
            }
        } else ""

        val docCtx = if (includeDocuments) {
            val allChunks = documentDao.getAllChunksOnce()
            val scoredChunks = allChunks.map { chunk ->
                chunk to scoreOverlap(queryTokens, tokenize("${chunk.documentTitle} ${chunk.content}"))
            }.filter { it.second > 0.0 }
                .sortedByDescending { it.second }
                .take(maxDocChunks)

            scoredChunks.joinToString("\n") { (c, _) ->
                "- [${c.documentTitle} #${c.chunkIndex + 1}]: ${c.content}"
            }
        } else ""

        RagSearchResult(memoryContext = memCtx, documentContext = docCtx)
    }

    private fun tokenize(text: String): Set<String> {
        val norm = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace("đ", "d")
            .replace(Regex("[^a-z0-9 ]"), " ")
        return norm.split(" ").filter { it.length >= 2 }.toSet()
    }

    private fun scoreOverlap(q: Set<String>, doc: Set<String>): Double {
        if (q.isEmpty() || doc.isEmpty()) return 0.0
        val inter = q.count { it in doc }
        return inter.toDouble() / kotlin.math.sqrt(doc.size.toDouble())
    }
}
