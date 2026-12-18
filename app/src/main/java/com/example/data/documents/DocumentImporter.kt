package com.example.data.documents

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.DocumentChunkEntity
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

class DocumentImporter(
    private val context: Context,
    private val documentDao: DocumentDao
) {
    suspend fun importUri(uri: Uri): Result<DocumentEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val mime = resolver.getType(uri) ?: "text/plain"
            var title = "Tài liệu"
            var sizeBytes = 0L

            resolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) title = cursor.getString(nameIdx) ?: title
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Không thể mở tệp đã chọn.")
            if (sizeBytes == 0L) sizeBytes = rawBytes.size.toLong()

            val extractedText = when {
                title.endsWith(".docx", ignoreCase = true) || mime.contains("wordprocessingml") ->
                    extractDocxText(ByteArrayInputStream(rawBytes))
                title.endsWith(".pdf", ignoreCase = true) || mime.contains("pdf") ->
                    extractPdfReadableText(rawBytes)
                else ->
                    String(rawBytes, Charsets.UTF_8)
            }.trim()

            require(extractedText.isNotBlank()) {
                "Không trích xuất được nội dung văn bản từ tệp $title."
            }

            val chunks = chunkText(extractedText)
            val docId = documentDao.insertDocument(
                DocumentEntity(
                    title = title,
                    mimeType = mime,
                    fileSizeBytes = sizeBytes,
                    chunkCount = chunks.size
                )
            )
            documentDao.insertChunks(
                chunks.mapIndexed { idx, chunk ->
                    DocumentChunkEntity(
                        documentId = docId,
                        documentTitle = title,
                        chunkIndex = idx,
                        content = chunk
                    )
                }
            )
            DocumentEntity(
                id = docId,
                title = title,
                mimeType = mime,
                fileSizeBytes = sizeBytes,
                chunkCount = chunks.size
            )
        }
    }

    private fun extractDocxText(input: InputStream): String {
        val sb = StringBuilder()
        ZipInputStream(input).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val factory = XmlPullParserFactory.newInstance()
                    val parser = factory.newPullParser()
                    parser.setInput(zis, "UTF-8")
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        if (event == XmlPullParser.START_TAG && parser.name == "t") {
                            sb.append(parser.nextText())
                        } else if (event == XmlPullParser.START_TAG && parser.name == "p") {
                            sb.append("\n")
                        }
                        event = parser.next()
                    }
                    break
                }
                entry = zis.nextEntry
            }
        }
        return sb.toString()
    }

    private fun extractPdfReadableText(bytes: ByteArray): String {
        // Lightweight pure-Kotlin PDF text stream extractor for uncompressed/UTF text objects
        val raw = String(bytes, Charsets.ISO_8859_1)
        val regex = Regex("\\(([^()]{2,200})\\)\\s*Tj")
        val matches = regex.findAll(raw).map { it.groupValues[1] }.toList()
        if (matches.isNotEmpty()) {
            return matches.joinToString(" ")
                .replace("\\n", "\n")
                .replace("\\(", "(")
                .replace("\\)", ")")
        }
        return "Tệp PDF đã được nhập (${bytes.size / 1024} KB). Lưu ý: PDF nén dạng ảnh/luồng mã hóa cần công cụ OCR bên ngoài để đọc toàn văn."
    }

    private fun chunkText(text: String, maxLen: Int = 520, overlap: Int = 80): List<String> {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.length <= maxLen) return listOf(clean)
        val result = mutableListOf<String>()
        var start = 0
        while (start < clean.length) {
            val end = (start + maxLen).coerceAtMost(clean.length)
            result.add(clean.substring(start, end))
            if (end >= clean.length) break
            start = (end - overlap).coerceAtLeast(start + 1)
        }
        return result
    }
}
