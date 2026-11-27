package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.local.OfflineChapterDao
import com.example.data.local.OfflineChapterEntity
import com.example.data.model.Book
import com.example.data.model.BookSearchHelper
import com.example.data.model.Bookmark
import com.example.data.model.CatalogBook
import com.example.data.model.Chapter
import com.example.data.model.PublicDomainCatalog
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File

class VozLibroRepository(
    private val db: FirebaseFirestore,
    private val offlineDao: OfflineChapterDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, offlineDao: OfflineChapterDao) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        offlineDao = offlineDao
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para sincronizar con la nube.")
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String?,
        initialLanguage: String = "es"
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesión de usuario inconsistente." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val initialProfile = UserProfile(
                    userId = uid,
                    displayName = displayName.ifBlank { "Lector" },
                    email = email,
                    preferredLanguage = initialLanguage.take(10).ifBlank { "es" }
                )
                docRef.set(initialProfile.toCreateMap()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferences(
        userId: String,
        playbackSpeed: Double,
        voicePitch: Double,
        themeMode: ThemeMode,
        textScale: Double,
        hapticFeedback: Boolean,
        spokenFeedback: Boolean,
        preferredLanguage: String
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Sesión de usuario inconsistente." }
            val updates = mapOf(
                "playbackSpeed" to playbackSpeed.coerceIn(0.5, 3.0),
                "voicePitch" to voicePitch.coerceIn(0.5, 2.0),
                "themeMode" to themeMode.name,
                "textScale" to textScale.coerceIn(1.0, 2.0),
                "hapticFeedback" to hapticFeedback,
                "spokenFeedback" to spokenFeedback,
                "preferredLanguage" to preferredLanguage.take(10).ifBlank { "es" },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeBooks(userId: String): Flow<List<Book>> = flow {
        val path = "users/$userId/books"
        emitAll(
            db.collection("users").document(userId).collection("books")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Book::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.lastPlayedAt ?: it.updatedAt ?: it.createdAt }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChapters(userId: String, bookId: String): Flow<List<Chapter>> = flow {
        val path = "users/$userId/books/$bookId/chapters"
        emitAll(
            db.collection("users").document(userId)
                .collection("books").document(bookId)
                .collection("chapters")
                .orderBy("chapterNumber", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Chapter::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getChaptersOnce(userId: String, bookId: String): Result<List<Chapter>> {
        val path = "users/$userId/books/$bookId/chapters"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val snap = db.collection("users").document(uid)
                .collection("books").document(bookId)
                .collection("chapters")
                .orderBy("chapterNumber", Query.Direction.ASCENDING)
                .get()
                .await()
            val chapters = snap.toObjects(
                Chapter::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(chapters)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun seedStarterBooksIfEmpty(userId: String): Result<Unit> {
        val path = "users/$userId/books"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val existing = db.collection("users").document(uid).collection("books")
                .limit(1)
                .get()
                .await()
            if (!existing.isEmpty) return Result.success(Unit)

            PublicDomainCatalog.books
                .filter { it.catalogId in PublicDomainCatalog.starterCatalogIds }
                .forEach { catalogBook ->
                    importCatalogBook(uid, catalogBook)
                }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importCatalogBook(userId: String, catalogBook: CatalogBook): Result<String> {
        var path = "users/$userId/books"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val booksCol = db.collection("users").document(uid).collection("books")
            val existing = booksCol.whereEqualTo("catalogId", catalogBook.catalogId).limit(1).get().await()
            if (!existing.isEmpty) {
                return Result.success(existing.documents.first().id)
            }

            val bookRef = booksCol.document()
            val bookId = bookRef.id
            path = bookRef.path

            val book = Book(
                userId = uid,
                title = catalogBook.title,
                author = catalogBook.author,
                synopsis = catalogBook.synopsis,
                coverKey = catalogBook.coverKey,
                sourceType = "CATALOG",
                catalogId = catalogBook.catalogId,
                language = catalogBook.language,
                category = catalogBook.category,
                tags = catalogBook.tags,
                favorite = false,
                chapterCount = catalogBook.chapters.size.toLong(),
                currentChapterIndex = 0L,
                currentParagraphIndex = 0L,
                progressPercent = 0L,
                totalDurationSeconds = catalogBook.totalDurationSeconds
            )

            val batch = db.batch()
            batch.set(bookRef, book.toCreateMap())
            catalogBook.chapters.forEach { catChapter ->
                val chRef = bookRef.collection("chapters").document()
                val chapter = Chapter(
                    userId = uid,
                    bookId = bookId,
                    chapterNumber = catChapter.chapterNumber.toLong(),
                    title = catChapter.title,
                    content = catChapter.content,
                    durationSeconds = catChapter.durationSeconds,
                    lastParagraphIndex = 0L,
                    completed = false
                )
                batch.set(chRef, chapter.toCreateMap())
            }
            batch.commit().await()
            Result.success(bookId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveScannedBook(
        userId: String,
        title: String,
        author: String,
        chapterTitle: String,
        recognizedText: String,
        language: String = "es",
        category: String = "",
        tags: List<String> = emptyList()
    ): Result<String> {
        var path = "users/$userId/books"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanText = recognizedText.trim().take(50000)
            require(cleanText.isNotBlank()) { "El texto reconocido no puede estar vacío." }

            val estimatedDuration = estimateDurationSeconds(cleanText)
            val bookRef = db.collection("users").document(uid).collection("books").document()
            val bookId = bookRef.id
            path = bookRef.path

            val book = Book(
                userId = uid,
                title = title.trim().ifBlank { "Libro escaneado" }.take(160),
                author = author.trim().ifBlank { "Captura OCR" }.take(120),
                synopsis = cleanText.take(180).replace("\n", " "),
                coverKey = "scanned",
                sourceType = "SCANNED",
                catalogId = null,
                language = language.take(10).ifBlank { "es" },
                category = category.trim().take(60),
                tags = BookSearchHelper.cleanTags(tags),
                favorite = false,
                chapterCount = 1L,
                currentChapterIndex = 0L,
                currentParagraphIndex = 0L,
                progressPercent = 0L,
                totalDurationSeconds = estimatedDuration
            )

            val chapterRef = bookRef.collection("chapters").document()
            val chapter = Chapter(
                userId = uid,
                bookId = bookId,
                chapterNumber = 1L,
                title = chapterTitle.trim().ifBlank { "Página 1" }.take(160),
                content = cleanText,
                durationSeconds = estimatedDuration,
                lastParagraphIndex = 0L,
                completed = false
            )

            val batch = db.batch()
            batch.set(bookRef, book.toCreateMap())
            batch.set(chapterRef, chapter.toCreateMap())
            batch.commit().await()
            Result.success(bookId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun appendScannedChapter(
        userId: String,
        bookId: String,
        chapterTitle: String,
        recognizedText: String
    ): Result<String> {
        var path = "users/$userId/books/$bookId/chapters"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookId.isNotBlank())
            val cleanText = recognizedText.trim().take(50000)
            require(cleanText.isNotBlank()) { "El texto reconocido no puede estar vacío." }

            val bookRef = db.collection("users").document(uid).collection("books").document(bookId)
            val bookSnap = bookRef.get().await()
            val currentBook = bookSnap.toObject(Book::class.java)
                ?: throw IllegalStateException("Libro no encontrado.")

            val nextNumber = (currentBook.chapterCount + 1L).coerceIn(1L, 500L)
            val duration = estimateDurationSeconds(cleanText)
            val chRef = bookRef.collection("chapters").document()
            path = chRef.path

            val chapter = Chapter(
                userId = uid,
                bookId = bookId,
                chapterNumber = nextNumber,
                title = chapterTitle.trim().ifBlank { "Página $nextNumber" }.take(160),
                content = cleanText,
                durationSeconds = duration,
                lastParagraphIndex = 0L,
                completed = false
            )

            val batch = db.batch()
            batch.set(chRef, chapter.toCreateMap())
            batch.update(
                bookRef,
                mapOf(
                    "chapterCount" to nextNumber,
                    "totalDurationSeconds" to (currentBook.totalDurationSeconds + duration).coerceAtMost(1000000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(chRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBookProgress(
        userId: String,
        bookId: String,
        chapterIndex: Int,
        paragraphIndex: Int,
        progressPercent: Int
    ): Result<Unit> {
        val path = "users/$userId/books/$bookId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookId.isNotBlank())
            db.collection("users").document(uid).collection("books").document(bookId)
                .update(
                    mapOf(
                        "currentChapterIndex" to chapterIndex.toLong().coerceIn(0L, 500L),
                        "currentParagraphIndex" to paragraphIndex.toLong().coerceIn(0L, 10000L),
                        "progressPercent" to progressPercent.toLong().coerceIn(0L, 100L),
                        "lastPlayedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChapterProgress(
        userId: String,
        bookId: String,
        chapterId: String,
        paragraphIndex: Int,
        completed: Boolean
    ): Result<Unit> {
        val path = "users/$userId/books/$bookId/chapters/$chapterId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookId.isNotBlank() && chapterId.isNotBlank())
            db.collection("users").document(uid)
                .collection("books").document(bookId)
                .collection("chapters").document(chapterId)
                .update(
                    mapOf(
                        "lastParagraphIndex" to paragraphIndex.toLong().coerceIn(0L, 10000L),
                        "completed" to completed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChapterContent(
        userId: String,
        bookId: String,
        chapterId: String,
        title: String,
        content: String
    ): Result<Unit> {
        val path = "users/$userId/books/$bookId/chapters/$chapterId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val cleanTitle = title.trim().take(160).ifBlank { "Capítulo" }
            val cleanContent = content.trim().take(50000).ifBlank { "Sin texto." }
            val duration = estimateDurationSeconds(cleanContent)
            db.collection("users").document(uid)
                .collection("books").document(bookId)
                .collection("chapters").document(chapterId)
                .update(
                    mapOf(
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "durationSeconds" to duration,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleBookFavorite(userId: String, bookId: String, favorite: Boolean): Result<Unit> {
        val path = "users/$userId/books/$bookId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookId.isNotBlank())
            db.collection("users").document(uid).collection("books").document(bookId)
                .update(
                    mapOf(
                        "favorite" to favorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBookOrganization(
        userId: String,
        bookId: String,
        category: String,
        tags: List<String>
    ): Result<Unit> {
        val path = "users/$userId/books/$bookId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookId.isNotBlank())
            db.collection("users").document(uid).collection("books").document(bookId)
                .update(
                    mapOf(
                        "category" to category.trim().take(60),
                        "tags" to BookSearchHelper.cleanTags(tags),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeBookmarks(userId: String, bookId: String): Flow<List<Bookmark>> = flow {
        val path = "users/$userId/books/$bookId/bookmarks"
        emitAll(
            db.collection("users").document(userId)
                .collection("books").document(bookId)
                .collection("bookmarks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Bookmark::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addBookmark(
        userId: String,
        bookId: String,
        chapterId: String,
        chapterNumber: Int,
        chapterTitle: String,
        paragraphIndex: Int,
        snippet: String,
        note: String
    ): Result<String> {
        var path = "users/$userId/books/$bookId/bookmarks"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookId.isNotBlank() && chapterId.isNotBlank())
            val bmRef = db.collection("users").document(uid)
                .collection("books").document(bookId)
                .collection("bookmarks").document()
            path = bmRef.path
            val bookmark = Bookmark(
                userId = uid,
                bookId = bookId,
                chapterId = chapterId,
                chapterNumber = chapterNumber.toLong().coerceIn(1L, 500L),
                chapterTitle = chapterTitle,
                paragraphIndex = paragraphIndex.toLong().coerceIn(0L, 10000L),
                snippet = snippet,
                note = note
            )
            bmRef.set(bookmark.toCreateMap()).await()
            Result.success(bmRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBookmark(userId: String, bookId: String, bookmarkId: String): Result<Unit> {
        val path = "users/$userId/books/$bookId/bookmarks/$bookmarkId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            require(bookId.isNotBlank() && bookmarkId.isNotBlank())
            db.collection("users").document(uid)
                .collection("books").document(bookId)
                .collection("bookmarks").document(bookmarkId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBook(userId: String, bookId: String, appFilesDir: File): Result<Unit> {
        val path = "users/$userId/books/$bookId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val bookRef = db.collection("users").document(uid).collection("books").document(bookId)
            val chaptersSnap = bookRef.collection("chapters").get().await()
            val bookmarksSnap = bookRef.collection("bookmarks").get().await()

            val refsToDelete = buildList {
                chaptersSnap.documents.forEach { add(it.reference) }
                bookmarksSnap.documents.forEach { add(it.reference) }
                add(bookRef)
            }
            refsToDelete.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }

            offlineDao.deleteByBook(uid, bookId)
            runCatching { File(appFilesDir, "offline_audio/$bookId").deleteRecursively() }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- OFFLINE ROOM CACHE OPERATIONS ---
    fun observeAllOfflineChapters(userId: String): Flow<List<OfflineChapterEntity>> =
        offlineDao.observeAllForUser(userId)

    fun observeOfflineChaptersForBook(userId: String, bookId: String): Flow<List<OfflineChapterEntity>> =
        offlineDao.observeForBook(userId, bookId)

    suspend fun getOfflineChapter(userId: String, chapterId: String): OfflineChapterEntity? =
        offlineDao.getById(userId, chapterId)

    suspend fun saveOfflineChapter(entity: OfflineChapterEntity) =
        offlineDao.upsert(entity)

    suspend fun removeOfflineChapter(userId: String, chapterId: String, localPath: String?) {
        offlineDao.deleteById(userId, chapterId)
        if (!localPath.isNullOrBlank()) {
            runCatching { File(localPath).delete() }
        }
    }

    suspend fun clearAllOfflineChapters(userId: String, appFilesDir: File) {
        offlineDao.deleteAllForUser(userId)
        runCatching { File(appFilesDir, "offline_audio").deleteRecursively() }
    }

    private fun estimateDurationSeconds(text: String): Long {
        val wordCount = text.split(Regex("\\s+")).count { it.isNotBlank() }
        return ((wordCount / 2.3).toLong()).coerceIn(10L, 100000L)
    }
}
