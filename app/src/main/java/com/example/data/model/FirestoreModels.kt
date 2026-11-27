package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.Normalizer

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object BookSearchHelper {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalize(input: String): String {
        val decomposed = Normalizer.normalize(input.trim().lowercase(), Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "")
    }

    fun cleanTags(rawTags: List<String>): List<String> =
        rawTags.map { it.trim().removePrefix("#").take(32) }
            .filter { it.isNotBlank() }
            .distinctBy { normalize(it) }
            .take(10)

    fun parseTagsInput(raw: String): List<String> =
        cleanTags(raw.split(",", ";", "#"))

    fun matchesBook(
        title: String,
        author: String,
        synopsis: String,
        category: String,
        tags: List<String>,
        query: String,
        selectedCategory: String?
    ): Boolean {
        if (!selectedCategory.isNullOrBlank()) {
            if (normalize(category) != normalize(selectedCategory)) return false
        }
        val cleanQuery = normalize(query)
        if (cleanQuery.isBlank()) return true
        val haystack = listOf(title, author, synopsis, category, tags.joinToString(" "))
            .joinToString(" ")
        return normalize(haystack).contains(cleanQuery)
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val playbackSpeed: Double = 1.0,
    val voicePitch: Double = 1.0,
    val themeMode: String = ThemeMode.DARK.name,
    val textScale: Double = 1.0,
    val hapticFeedback: Boolean = true,
    val spokenFeedback: Boolean = false,
    val preferredLanguage: String = "es",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedThemeMode(): ThemeMode = ThemeMode.fromRaw(themeMode)

    fun toCreateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "displayName" to displayName.take(100).ifBlank { "Lector" },
            "email" to email?.takeIf { it.isNotBlank() }?.take(120),
            "playbackSpeed" to playbackSpeed.coerceIn(0.5, 3.0),
            "voicePitch" to voicePitch.coerceIn(0.5, 2.0),
            "themeMode" to ThemeMode.fromRaw(themeMode).name,
            "textScale" to textScale.coerceIn(1.0, 2.0),
            "hapticFeedback" to hapticFeedback,
            "spokenFeedback" to spokenFeedback,
            "preferredLanguage" to preferredLanguage.take(10).ifBlank { "es" },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class Book(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val author: String = "",
    val synopsis: String = "",
    val coverKey: String = "classic",
    val sourceType: String = "CATALOG",
    val catalogId: String? = null,
    val language: String = "es",
    val category: String = "",
    val tags: List<String> = emptyList(),
    val favorite: Boolean = false,
    val chapterCount: Long = 0L,
    val currentChapterIndex: Long = 0L,
    val currentParagraphIndex: Long = 0L,
    val progressPercent: Long = 0L,
    val totalDurationSeconds: Long = 0L,
    val lastPlayedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun matches(query: String, selectedCategory: String? = null): Boolean =
        BookSearchHelper.matchesBook(
            title = title,
            author = author,
            synopsis = synopsis,
            category = category,
            tags = tags,
            query = query,
            selectedCategory = selectedCategory
        )

    fun toCreateMap(): Map<String, Any> {
        val cleanCategory = category.trim().take(60)
        val cleanTags = BookSearchHelper.cleanTags(tags)
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "title" to title.trim().take(160).ifBlank { "Libro sin título" },
            "author" to author.trim().take(120).ifBlank { "Autor desconocido" },
            "synopsis" to synopsis.trim().take(1000),
            "coverKey" to coverKey.takeIf { it in listOf("classic", "nature", "poetry", "scanned") }.orEmpty().ifBlank { "classic" },
            "sourceType" to sourceType.takeIf { it in listOf("CATALOG", "SCANNED") }.orEmpty().ifBlank { "CATALOG" },
            "catalogId" to catalogId?.takeIf { it.isNotBlank() }?.take(80),
            "language" to language.take(10).ifBlank { "es" },
            "category" to cleanCategory,
            "tags" to cleanTags,
            "favorite" to favorite,
            "chapterCount" to chapterCount.coerceIn(0L, 500L),
            "currentChapterIndex" to currentChapterIndex.coerceIn(0L, 500L),
            "currentParagraphIndex" to currentParagraphIndex.coerceIn(0L, 10000L),
            "progressPercent" to progressPercent.coerceIn(0L, 100L),
            "totalDurationSeconds" to totalDurationSeconds.coerceIn(0L, 1000000L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class Chapter(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookId: String = "",
    val chapterNumber: Long = 1L,
    val title: String = "",
    val content: String = "",
    val durationSeconds: Long = 60L,
    val lastParagraphIndex: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun paragraphs(): List<String> =
        content
            .split(Regex("\\n\\s*\\n|\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .flatMap { splitLongParagraph(it) }

    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "bookId" to bookId,
        "chapterNumber" to chapterNumber.coerceIn(1L, 500L),
        "title" to title.trim().take(160).ifBlank { "Capítulo $chapterNumber" },
        "content" to content.trim().take(50000).ifBlank { "Contenido vacío." },
        "durationSeconds" to durationSeconds.coerceIn(1L, 100000L),
        "lastParagraphIndex" to lastParagraphIndex.coerceIn(0L, 10000L),
        "completed" to completed,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    companion object {
        const val MAX_PARAGRAPH_CHARS = 1500

        fun splitLongParagraph(paragraph: String, maxChars: Int = MAX_PARAGRAPH_CHARS): List<String> {
            val clean = paragraph.trim()
            if (clean.isEmpty()) return emptyList()
            val safeMax = maxChars.coerceAtLeast(200)
            if (clean.length <= safeMax) return listOf(clean)

            val chunks = mutableListOf<String>()
            var start = 0
            while (start < clean.length) {
                val remaining = clean.length - start
                if (remaining <= safeMax) {
                    val tail = clean.substring(start).trim()
                    if (tail.isNotEmpty()) chunks.add(tail)
                    break
                }

                val endLimit = start + safeMax
                var splitAt = -1

                // Prefer splitting cleanly after sentence punctuation near the end of the window
                val minSentenceSearch = start + (safeMax / 2)
                for (i in endLimit - 1 downTo minSentenceSearch) {
                    val ch = clean[i]
                    if (ch == '.' || ch == '!' || ch == '?' || ch == ';') {
                        splitAt = i + 1
                        break
                    }
                }

                // Fallback to the nearest whitespace so words are never broken mid-syllable
                if (splitAt <= start) {
                    val minWordSearch = start + (safeMax / 3)
                    for (i in endLimit downTo minWordSearch) {
                        if (clean[i].isWhitespace()) {
                            splitAt = i
                            break
                        }
                    }
                }

                if (splitAt <= start) {
                    splitAt = endLimit
                }

                val slice = clean.substring(start, splitAt).trim()
                if (slice.isNotEmpty()) {
                    chunks.add(slice)
                }
                start = splitAt
                while (start < clean.length && clean[start].isWhitespace()) {
                    start++
                }
            }
            return chunks
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Bookmark(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bookId: String = "",
    val chapterId: String = "",
    val chapterNumber: Long = 1L,
    val chapterTitle: String = "",
    val paragraphIndex: Long = 0L,
    val snippet: String = "",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "bookId" to bookId,
        "chapterId" to chapterId,
        "chapterNumber" to chapterNumber.coerceIn(1L, 500L),
        "chapterTitle" to chapterTitle.trim().take(160).ifBlank { "Capítulo $chapterNumber" },
        "paragraphIndex" to paragraphIndex.coerceIn(0L, 10000L),
        "snippet" to snippet.trim().take(200),
        "note" to note.trim().take(120),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
