package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.audio.AudioPlayerManager
import com.example.audio.PlayerState
import com.example.data.local.OfflineChapterEntity
import com.example.data.model.Book
import com.example.data.model.BookSearchHelper
import com.example.data.model.Bookmark
import com.example.data.model.CatalogBook
import com.example.data.model.Chapter
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.remote.VozLibroRepository
import com.example.i18n.AppLanguageManager
import com.example.ocr.BookTextRecognizer
import com.example.security.SecurityAuditState
import com.example.security.SecurityMaintenanceManager
import com.example.ui.theme.DisplayComfortManager
import com.example.ui.theme.DisplayComfortState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

sealed interface OcrUiState {
    data object Idle : OcrUiState
    data object Processing : OcrUiState
    data class Ready(val text: String) : OcrUiState
    data class Error(val message: String) : OcrUiState
}

class DeviceMediaBridge(context: Context) {
    val appContext: Context = context.applicationContext
    val filesDir: File get() = appContext.filesDir

    fun getString(@StringRes resId: Int, vararg formatArgs: Any): String {
        val localized = ContextCompat.getContextForLanguage(appContext)
        return if (formatArgs.isEmpty()) {
            localized.getString(resId)
        } else {
            localized.getString(resId, *formatArgs)
        }
    }

    fun createCameraUri(): Uri = BookTextRecognizer.createCameraImageUri(appContext)

    suspend fun extractText(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        BookTextRecognizer.extractTextFromUri(appContext, uri)
    }

    fun createAudioPlayer(
        scope: kotlinx.coroutines.CoroutineScope,
        onProgressSync: (bookId: String, chapterId: String, chapterIndex: Int, paragraphIndex: Int, progressPercent: Int, chapterCompleted: Boolean) -> Unit
    ): AudioPlayerManager = AudioPlayerManager(appContext, scope, onProgressSync)
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: VozLibroRepository,
    private val mediaBridge: DeviceMediaBridge,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String?
) : ViewModel() {

    val playerManager: AudioPlayerManager = mediaBridge.createAudioPlayer(viewModelScope) { bookId, chapterId, chapterIndex, paragraphIndex, progressPercent, chapterCompleted ->
        viewModelScope.launch {
            repository.updateBookProgress(
                userId = currentUserId,
                bookId = bookId,
                chapterIndex = chapterIndex,
                paragraphIndex = paragraphIndex,
                progressPercent = progressPercent
            )
            repository.updateChapterProgress(
                userId = currentUserId,
                bookId = bookId,
                chapterId = chapterId,
                paragraphIndex = paragraphIndex,
                completed = chapterCompleted
            )
        }
    }

    val playerState: StateFlow<PlayerState> = playerManager.state

    private val _optimisticProfile = MutableStateFlow<UserProfile?>(null)
    private var prefsPersistJob: Job? = null

    val userProfile: StateFlow<UserProfile?> = combine(
        repository.observeUserProfile(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                Log.w(TAG, "Error observing user profile", firestoreError ?: error)
                emit(null)
            },
        _optimisticProfile
    ) { remote, optimistic ->
        optimistic ?: remote
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null
    )

    val booksState: StateFlow<UiState<List<Book>>> = repository.observeBooks(currentUserId)
        .map<List<Book>, UiState<List<Book>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing books", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: mediaBridge.getString(R.string.msg_library_load_error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val offlineChapters: StateFlow<List<OfflineChapterEntity>> =
        repository.observeAllOfflineChapters(currentUserId)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = emptyList()
            )

    private val _selectedBookId = MutableStateFlow<String?>(null)
    val selectedBookChapters: StateFlow<UiState<List<Chapter>>> = _selectedBookId
        .flatMapLatest { bookId ->
            if (bookId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeChapters(currentUserId, bookId)
                    .map<List<Chapter>, UiState<List<Chapter>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing chapters for $bookId", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: mediaBridge.getString(R.string.msg_chapters_load_error)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val selectedBookBookmarks: StateFlow<UiState<List<Bookmark>>> = _selectedBookId
        .flatMapLatest { bookId ->
            if (bookId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeBookmarks(currentUserId, bookId)
                    .map<List<Bookmark>, UiState<List<Bookmark>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        Log.w(TAG, "Error observing bookmarks for $bookId", firestoreError ?: error)
                        emit(UiState.Error(firestoreError?.localizedMessage ?: mediaBridge.getString(R.string.msg_bookmarks_load_error)))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Success(emptyList())
        )

    val activePlayerBookmarks: StateFlow<List<Bookmark>> = playerState
        .map { it.currentBook?.id }
        .distinctUntilChanged()
        .flatMapLatest { bookId ->
            if (bookId.isNullOrBlank() || bookId == "preview_scan") {
                flowOf(emptyList())
            } else {
                repository.observeBookmarks(currentUserId, bookId)
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing player bookmarks for $bookId", error)
                        emit(emptyList())
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList()
        )

    private val _downloadingChapterIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingChapterIds: StateFlow<Set<String>> = _downloadingChapterIds.asStateFlow()

    private val _downloadProgressByChapterId = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgressByChapterId: StateFlow<Map<String, Float>> = _downloadProgressByChapterId.asStateFlow()

    private val activeDownloadJobs = ConcurrentHashMap<String, Job>()
    private val downloadingBookByChapterId = ConcurrentHashMap<String, String>()
    private var batchDownloadJob: Job? = null

    private val _ocrState = MutableStateFlow<OcrUiState>(OcrUiState.Idle)
    val ocrState: StateFlow<OcrUiState> = _ocrState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusySaving = MutableStateFlow(false)
    val isBusySaving: StateFlow<Boolean> = _isBusySaving.asStateFlow()

    private val _isRunningSecurityCheck = MutableStateFlow(false)
    val securityAuditState: StateFlow<SecurityAuditState> = combine(
        SecurityMaintenanceManager.observeAuditState(mediaBridge.appContext),
        _isRunningSecurityCheck
    ) { audit, isRunning ->
        audit.copy(isChecking = isRunning)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = SecurityAuditState()
    )

    val displayComfortState: StateFlow<DisplayComfortState> =
        DisplayComfortManager.observe(mediaBridge.appContext)
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = DisplayComfortState()
            )

    init {
        viewModelScope.launch {
            val initialLang = AppLanguageManager.currentLanguageCode()
            repository.ensureUserProfile(
                userId = currentUserId,
                displayName = initialDisplayName,
                email = initialEmail,
                initialLanguage = initialLang
            )
            repository.seedStarterBooksIfEmpty(currentUserId)
        }
        viewModelScope.launch {
            userProfile.collect { profile ->
                if (profile != null) {
                    playerManager.applyUserAudioSettings(
                        speed = profile.playbackSpeed.toFloat(),
                        pitch = profile.voicePitch.toFloat(),
                        language = profile.preferredLanguage
                    )
                }
            }
        }
        viewModelScope.launch {
            offlineChapters.collect { chapters ->
                val pathsByChapterId = chapters.mapNotNull { ch ->
                    val path = ch.localAudioPath
                    if (!path.isNullOrBlank()) ch.chapterId to path else null
                }.toMap()
                playerManager.updateOfflineChapters(
                    chapterIds = chapters.map { it.chapterId }.toSet(),
                    pathsByChapterId = pathsByChapterId
                )
            }
        }
    }

    fun runSecurityAndUpdateCheck() {
        if (_isRunningSecurityCheck.value) return
        viewModelScope.launch {
            _isRunningSecurityCheck.value = true
            try {
                val result = SecurityMaintenanceManager.runAudit(mediaBridge.appContext)
                val totalCleaned = result.cleanedTempFiles + result.repairedCacheEntries
                announceIfEnabled(
                    mediaBridge.getString(R.string.msg_security_check_complete, totalCleaned)
                )
            } finally {
                _isRunningSecurityCheck.value = false
            }
        }
    }

    fun setAutoMonthlyUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            SecurityMaintenanceManager.setAutoMonthlyUpdateEnabled(mediaBridge.appContext, enabled)
            val msgRes = if (enabled) R.string.msg_monthly_auto_on else R.string.msg_monthly_auto_off
            announceIfEnabled(mediaBridge.getString(msgRes))
        }
    }

    fun setHdVisionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            DisplayComfortManager.setHdVisionEnabled(mediaBridge.appContext, enabled)
        }
    }

    fun setEyeCareFilterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            DisplayComfortManager.setEyeCareFilterEnabled(mediaBridge.appContext, enabled)
        }
    }

    fun setEyeCareWarmth(level: Float) {
        viewModelScope.launch {
            DisplayComfortManager.setWarmthLevel(mediaBridge.appContext, level)
        }
    }

    fun setEyeCareAntiGlare(level: Float) {
        viewModelScope.launch {
            DisplayComfortManager.setAntiGlareLevel(mediaBridge.appContext, level)
        }
    }

    fun selectBook(bookId: String) {
        _selectedBookId.value = bookId
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun announceIfEnabled(message: String) {
        _snackbarMessage.value = message
        if (userProfile.value?.spokenFeedback == true) {
            playerManager.speakAccessibilityCue(message)
        }
    }

    fun updatePreferences(
        playbackSpeed: Float? = null,
        voicePitch: Float? = null,
        themeMode: ThemeMode? = null,
        textScale: Float? = null,
        hapticFeedback: Boolean? = null,
        spokenFeedback: Boolean? = null,
        preferredLanguage: String? = null
    ) {
        val current = userProfile.value ?: UserProfile(
            userId = currentUserId,
            displayName = mediaBridge.getString(R.string.common_reader_fallback)
        )
        val newSpeed = (playbackSpeed?.toDouble() ?: current.playbackSpeed).coerceIn(0.5, 3.0)
        val newPitch = (voicePitch?.toDouble() ?: current.voicePitch).coerceIn(0.5, 2.0)
        val newTheme = themeMode ?: current.resolvedThemeMode()
        val newScale = (textScale?.toDouble() ?: current.textScale).coerceIn(1.0, 1.8)
        val newHaptic = hapticFeedback ?: current.hapticFeedback
        val newSpoken = spokenFeedback ?: current.spokenFeedback
        val newLang = preferredLanguage ?: current.preferredLanguage

        _optimisticProfile.value = current.copy(
            playbackSpeed = newSpeed,
            voicePitch = newPitch,
            themeMode = newTheme.name,
            textScale = newScale,
            hapticFeedback = newHaptic,
            spokenFeedback = newSpoken,
            preferredLanguage = newLang
        )
        playerManager.applyUserAudioSettings(newSpeed.toFloat(), newPitch.toFloat(), newLang)

        prefsPersistJob?.cancel()
        prefsPersistJob = viewModelScope.launch {
            kotlinx.coroutines.delay(PREFS_DEBOUNCE_MS)
            val res = repository.updatePreferences(
                userId = currentUserId,
                playbackSpeed = newSpeed,
                voicePitch = newPitch,
                themeMode = newTheme,
                textScale = newScale,
                hapticFeedback = newHaptic,
                spokenFeedback = newSpoken,
                preferredLanguage = newLang
            )
            _optimisticProfile.value = null
            if (res.isFailure) {
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_prefs_save_error)
            }
        }
    }

    fun importCatalogBook(catalogBook: CatalogBook, onImported: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusySaving.value = true
            val result = repository.importCatalogBook(currentUserId, catalogBook)
            _isBusySaving.value = false
            result.onSuccess { bookId ->
                announceIfEnabled(mediaBridge.getString(R.string.msg_book_imported, catalogBook.title))
                onImported(bookId)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: mediaBridge.getString(R.string.msg_book_import_error)
            }
        }
    }

    fun playBook(book: Book, chapterIndex: Int? = null, paragraphIndex: Int? = null, onReady: () -> Unit = {}) {
        viewModelScope.launch {
            try {
                val chaptersResult = repository.getChaptersOnce(currentUserId, book.id)
                val chapters = chaptersResult.getOrNull()?.takeIf { it.isNotEmpty() }
                    ?: loadOfflineFallbackChapters(book.id)
                if (chapters.isEmpty()) {
                    _snackbarMessage.value = chaptersResult.exceptionOrNull()?.localizedMessage
                        ?.takeIf { it.isNotBlank() }
                        ?: mediaBridge.getString(R.string.msg_no_chapters_available)
                    return@launch
                }
                val targetChapterIdx = (chapterIndex ?: book.currentChapterIndex.toInt()).coerceIn(0, chapters.lastIndex)
                val targetChapter = chapters[targetChapterIdx]
                val targetParagraphIdx = paragraphIndex ?: if (targetChapterIdx == book.currentChapterIndex.toInt()) {
                    maxOf(book.currentParagraphIndex.toInt(), targetChapter.lastParagraphIndex.toInt())
                } else {
                    targetChapter.lastParagraphIndex.toInt()
                }
                val offlineEntity = withContext(Dispatchers.IO) {
                    repository.getOfflineChapter(currentUserId, targetChapter.id)
                }
                playerManager.loadAndPlay(
                    book = book,
                    chapters = chapters,
                    startChapterIndex = targetChapterIdx,
                    startParagraphIndex = targetParagraphIdx,
                    offlineAudioPath = offlineEntity?.localAudioPath
                )
                onReady()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to open book for playback", e)
                _snackbarMessage.value = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: mediaBridge.getString(R.string.msg_playback_load_error)
            }
        }
    }

    private fun loadOfflineFallbackChapters(bookId: String): List<Chapter> {
        return offlineChapters.value
            .filter { it.bookId == bookId }
            .sortedBy { it.chapterNumber }
            .map { entity ->
                Chapter(
                    id = entity.chapterId,
                    userId = entity.userId,
                    bookId = entity.bookId,
                    chapterNumber = entity.chapterNumber.toLong(),
                    title = entity.title,
                    content = entity.content,
                    durationSeconds = entity.durationSeconds
                )
            }
    }

    fun downloadChapterOffline(book: Book, chapter: Chapter) {
        if (_downloadingChapterIds.value.contains(chapter.id)) return
        downloadingBookByChapterId[chapter.id] = book.id
        val job = viewModelScope.launch {
            _downloadingChapterIds.update { it + chapter.id }
            _downloadProgressByChapterId.update { it + (chapter.id to 0.02f) }
            try {
                val targetFile = File(mediaBridge.filesDir, "offline_audio/${book.id}/${chapter.id}.wav")
                val synthesized = withContext(Dispatchers.IO) {
                    playerManager.synthesizeChapterToFile(
                        text = chapter.content,
                        language = book.language,
                        targetFile = targetFile,
                        onProgress = { progress ->
                            _downloadProgressByChapterId.update { it + (chapter.id to progress) }
                        }
                    )
                }
                val savedPath = if (synthesized) targetFile.absolutePath else null
                val bytes = if (synthesized) targetFile.length() else chapter.content.toByteArray().size.toLong()
                repository.saveOfflineChapter(
                    OfflineChapterEntity(
                        chapterId = chapter.id,
                        userId = currentUserId,
                        bookId = book.id,
                        bookTitle = book.title,
                        bookAuthor = book.author,
                        coverKey = book.coverKey,
                        chapterNumber = chapter.chapterNumber.toInt(),
                        title = chapter.title,
                        content = chapter.content,
                        localAudioPath = savedPath,
                        fileSizeBytes = bytes,
                        durationSeconds = chapter.durationSeconds
                    )
                )
                if (synthesized) {
                    announceIfEnabled(mediaBridge.getString(R.string.msg_chapter_offline_ready, chapter.title))
                } else {
                    _snackbarMessage.value = mediaBridge.getString(R.string.msg_chapter_offline_error)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Offline download failed", e)
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_chapter_offline_error)
            } finally {
                activeDownloadJobs.remove(chapter.id)
                downloadingBookByChapterId.remove(chapter.id)
                playerManager.purgeTempAudioFiles()
                _downloadingChapterIds.update { it - chapter.id }
                _downloadProgressByChapterId.update { it - chapter.id }
            }
        }
        activeDownloadJobs[chapter.id] = job
    }

    fun cancelChapterDownload(chapterId: String) {
        activeDownloadJobs.remove(chapterId)?.cancel()
        downloadingBookByChapterId.remove(chapterId)
        if (batchDownloadJob?.isActive == true && _downloadingChapterIds.value.contains(chapterId)) {
            batchDownloadJob?.cancel()
            batchDownloadJob = null
        }
        _downloadingChapterIds.update { it - chapterId }
        _downloadProgressByChapterId.update { it - chapterId }
        playerManager.purgeTempAudioFiles()
        _snackbarMessage.value = mediaBridge.getString(R.string.msg_download_canceled)
    }

    fun downloadAllChaptersOffline(book: Book, chapters: List<Chapter>) {
        batchDownloadJob?.cancel()
        batchDownloadJob = viewModelScope.launch {
            var failures = 0
            try {
                chapters.forEach { chapter ->
                    if (_downloadingChapterIds.value.contains(chapter.id)) return@forEach
                    val existing = withContext(Dispatchers.IO) {
                        repository.getOfflineChapter(currentUserId, chapter.id)
                    }
                    val hasValidAudio = existing != null &&
                        !existing.localAudioPath.isNullOrBlank() &&
                        File(existing.localAudioPath).let { it.exists() && it.length() > 44L }
                    if (!hasValidAudio) {
                        val ok = downloadChapterSync(book, chapter)
                        if (!ok) failures++
                    }
                }
                if (failures == 0) {
                    announceIfEnabled(mediaBridge.getString(R.string.msg_all_chapters_offline_ready, book.title))
                } else {
                    _snackbarMessage.value = mediaBridge.getString(R.string.msg_chapter_offline_error)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                playerManager.purgeTempAudioFiles()
            }
        }
    }

    private suspend fun downloadChapterSync(book: Book, chapter: Chapter): Boolean {
        downloadingBookByChapterId[chapter.id] = book.id
        _downloadingChapterIds.update { it + chapter.id }
        _downloadProgressByChapterId.update { it + (chapter.id to 0.02f) }
        return try {
            val targetFile = File(mediaBridge.filesDir, "offline_audio/${book.id}/${chapter.id}.wav")
            val synthesized = withContext(Dispatchers.IO) {
                playerManager.synthesizeChapterToFile(
                    text = chapter.content,
                    language = book.language,
                    targetFile = targetFile,
                    onProgress = { progress ->
                        _downloadProgressByChapterId.update { it + (chapter.id to progress) }
                    }
                )
            }
            repository.saveOfflineChapter(
                OfflineChapterEntity(
                    chapterId = chapter.id,
                    userId = currentUserId,
                    bookId = book.id,
                    bookTitle = book.title,
                    bookAuthor = book.author,
                    coverKey = book.coverKey,
                    chapterNumber = chapter.chapterNumber.toInt(),
                    title = chapter.title,
                    content = chapter.content,
                    localAudioPath = if (synthesized) targetFile.absolutePath else null,
                    fileSizeBytes = if (synthesized) targetFile.length() else chapter.content.toByteArray().size.toLong(),
                    durationSeconds = chapter.durationSeconds
                )
            )
            synthesized
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Batch chapter download failed for ${chapter.id}", e)
            false
        } finally {
            downloadingBookByChapterId.remove(chapter.id)
            playerManager.purgeTempAudioFiles()
            _downloadingChapterIds.update { it - chapter.id }
            _downloadProgressByChapterId.update { it - chapter.id }
        }
    }

    fun removeOfflineChapter(chapterId: String) {
        viewModelScope.launch {
            val existing = repository.getOfflineChapter(currentUserId, chapterId)
            repository.removeOfflineChapter(currentUserId, chapterId, existing?.localAudioPath)
            _snackbarMessage.value = mediaBridge.getString(R.string.msg_offline_removed)
        }
    }

    fun clearAllOfflineDownloads() {
        viewModelScope.launch {
            repository.clearAllOfflineChapters(currentUserId, mediaBridge.filesDir)
            announceIfEnabled(mediaBridge.getString(R.string.msg_offline_cleared))
        }
    }

    fun createCameraCaptureUri(): Uri = mediaBridge.createCameraUri()

    fun processBookImage(uri: Uri) {
        viewModelScope.launch {
            _ocrState.value = OcrUiState.Processing
            val res = mediaBridge.extractText(uri)
            res.onSuccess { text ->
                _ocrState.value = OcrUiState.Ready(text)
                announceIfEnabled(mediaBridge.getString(R.string.msg_ocr_success))
            }.onFailure { err ->
                val msg = err.localizedMessage ?: mediaBridge.getString(R.string.msg_ocr_error)
                _ocrState.value = OcrUiState.Error(msg)
                announceIfEnabled(msg)
            }
        }
    }

    fun resetOcrState() {
        _ocrState.value = OcrUiState.Idle
    }

    fun saveScannedAsNewBook(
        title: String,
        author: String,
        chapterTitle: String,
        text: String,
        category: String = "",
        tags: List<String> = emptyList(),
        playImmediately: Boolean,
        onSaved: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusySaving.value = true
            val lang = userProfile.value?.preferredLanguage ?: "es"
            val cleanCategory = category.trim().take(60)
            val cleanTags = BookSearchHelper.cleanTags(tags)
            val result = repository.saveScannedBook(
                userId = currentUserId,
                title = title,
                author = author,
                chapterTitle = chapterTitle,
                recognizedText = text,
                language = lang,
                category = cleanCategory,
                tags = cleanTags
            )
            _isBusySaving.value = false
            result.onSuccess { bookId ->
                _ocrState.value = OcrUiState.Idle
                announceIfEnabled(mediaBridge.getString(R.string.msg_book_saved))
                if (playImmediately) {
                    val tempBook = Book(
                        id = bookId,
                        userId = currentUserId,
                        title = title.ifBlank { mediaBridge.getString(R.string.scanner_default_title) },
                        author = author.ifBlank { mediaBridge.getString(R.string.scanner_default_author) },
                        coverKey = "scanned",
                        sourceType = "SCANNED",
                        language = lang,
                        category = cleanCategory,
                        tags = cleanTags,
                        chapterCount = 1L
                    )
                    playBook(tempBook, 0, 0)
                }
                onSaved(bookId)
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: mediaBridge.getString(R.string.msg_book_save_error)
            }
        }
    }

    fun toggleFavorite(book: Book) {
        val nextFavorite = !book.favorite
        viewModelScope.launch {
            val res = repository.toggleBookFavorite(currentUserId, book.id, nextFavorite)
            if (res.isSuccess) {
                val msgRes = if (nextFavorite) R.string.msg_favorite_added else R.string.msg_favorite_removed
                announceIfEnabled(mediaBridge.getString(msgRes, book.title))
            } else {
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_prefs_save_error)
            }
        }
    }

    fun updateBookOrganization(bookId: String, category: String, tags: List<String>) {
        viewModelScope.launch {
            val res = repository.updateBookOrganization(
                userId = currentUserId,
                bookId = bookId,
                category = category,
                tags = BookSearchHelper.cleanTags(tags)
            )
            if (res.isSuccess) {
                announceIfEnabled(mediaBridge.getString(R.string.msg_org_updated))
            } else {
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_prefs_save_error)
            }
        }
    }

    fun addPlayerBookmark(note: String = "") {
        val state = playerState.value
        val book = state.currentBook ?: return
        val chapter = state.currentChapter ?: return
        if (book.id.isBlank() || book.id == "preview_scan") return
        val snippet = state.paragraphs.getOrNull(state.currentParagraphIndex).orEmpty().take(180)
        viewModelScope.launch {
            val res = repository.addBookmark(
                userId = currentUserId,
                bookId = book.id,
                chapterId = chapter.id,
                chapterNumber = chapter.chapterNumber.toInt(),
                chapterTitle = chapter.title,
                paragraphIndex = state.currentParagraphIndex,
                snippet = snippet,
                note = note
            )
            if (res.isSuccess) {
                announceIfEnabled(mediaBridge.getString(R.string.msg_bookmark_saved))
            } else {
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_prefs_save_error)
            }
        }
    }

    fun deleteBookmark(bookId: String, bookmarkId: String) {
        viewModelScope.launch {
            val res = repository.deleteBookmark(currentUserId, bookId, bookmarkId)
            if (res.isSuccess) {
                announceIfEnabled(mediaBridge.getString(R.string.msg_bookmark_deleted))
            } else {
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_prefs_save_error)
            }
        }
    }

    fun appendScannedToBook(
        book: Book,
        chapterTitle: String,
        text: String,
        onSaved: () -> Unit
    ) {
        viewModelScope.launch {
            _isBusySaving.value = true
            val res = repository.appendScannedChapter(
                userId = currentUserId,
                bookId = book.id,
                chapterTitle = chapterTitle,
                recognizedText = text
            )
            _isBusySaving.value = false
            res.onSuccess {
                _ocrState.value = OcrUiState.Idle
                announceIfEnabled(mediaBridge.getString(R.string.msg_chapter_appended, book.title))
                onSaved()
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: mediaBridge.getString(R.string.msg_chapter_append_error)
            }
        }
    }

    fun updateChapterText(bookId: String, chapterId: String, title: String, content: String) {
        viewModelScope.launch {
            val res = repository.updateChapterContent(currentUserId, bookId, chapterId, title, content)
            if (res.isSuccess) {
                announceIfEnabled(mediaBridge.getString(R.string.msg_chapter_updated))
            } else {
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_chapter_update_error)
            }
        }
    }

    fun deleteBook(book: Book, onDeleted: () -> Unit) {
        viewModelScope.launch {
            val matchingChapters = downloadingBookByChapterId.entries
                .filter { it.value == book.id }
                .map { it.key }
            if (matchingChapters.isNotEmpty()) {
                batchDownloadJob?.cancel()
                batchDownloadJob = null
                matchingChapters.forEach { chId ->
                    activeDownloadJobs.remove(chId)?.cancel()
                    downloadingBookByChapterId.remove(chId)
                    _downloadingChapterIds.update { it - chId }
                    _downloadProgressByChapterId.update { it - chId }
                }
            }
            if (playerState.value.currentBook?.id == book.id) {
                playerManager.stopAndClear()
            }
            val res = repository.deleteBook(currentUserId, book.id, mediaBridge.filesDir)
            if (res.isSuccess) {
                announceIfEnabled(mediaBridge.getString(R.string.msg_book_deleted, book.title))
                onDeleted()
            } else {
                _snackbarMessage.value = mediaBridge.getString(R.string.msg_book_delete_error)
            }
        }
    }

    fun prepareSignOut() {
        playerManager.stopAndClear()
    }

    override fun onCleared() {
        super.onCleared()
        prefsPersistJob?.cancel()
        batchDownloadJob?.cancel()
        activeDownloadJobs.values.forEach { it.cancel() }
        activeDownloadJobs.clear()
        downloadingBookByChapterId.clear()
        playerManager.purgeTempAudioFiles()
        playerManager.release()
    }

    private companion object {
        const val TAG = "MainViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val PREFS_DEBOUNCE_MS = 300L
    }
}
