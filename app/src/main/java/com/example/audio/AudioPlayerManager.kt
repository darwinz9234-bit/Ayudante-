package com.example.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.Book
import com.example.data.model.Chapter
import com.example.i18n.AppLanguageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil

data class PlayerState(
    val currentBook: Book? = null,
    val chapters: List<Chapter> = emptyList(),
    val currentChapterIndex: Int = 0,
    val paragraphs: List<String> = emptyList(),
    val currentParagraphIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isOfflineAudioMode: Boolean = false,
    val offlineChapterIds: Set<String> = emptySet(),
    val playbackSpeed: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val languageCode: String = "es",
    val sleepTimerMinutesRemaining: Int? = null,
    val sleepAtEndOfChapter: Boolean = false,
    val ttsReady: Boolean = false,
    val ttsInitializing: Boolean = true,
    val ttsError: String? = null,
    val statusAnnouncement: String = "",
    val playbackPositionMs: Long = 0L,
    val totalDurationMs: Long = 0L,
    val backgroundServiceActive: Boolean = false
) {
    val currentChapter: Chapter? get() = chapters.getOrNull(currentChapterIndex)
    val chapterProgressFraction: Float
        get() = if (paragraphs.isEmpty()) 0f
        else ((currentParagraphIndex + 1).toFloat() / paragraphs.size.toFloat()).coerceIn(0f, 1f)
    val effectiveProgressFraction: Float
        get() = if (isOfflineAudioMode && totalDurationMs > 0L) {
            (playbackPositionMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            chapterProgressFraction
        }
    val overallProgressPercent: Int
        get() {
            if (chapters.isEmpty()) return 0
            return (((currentChapterIndex + effectiveProgressFraction) / chapters.size.toFloat()) * 100f)
                .toInt()
                .coerceIn(0, 100)
        }
    val estimatedRemainingMinutes: Int
        get() {
            if (isOfflineAudioMode && totalDurationMs > 0L) {
                val remMs = (totalDurationMs - playbackPositionMs).coerceAtLeast(0L)
                if (remMs <= 0L) return 0
                val scaledSeconds = (remMs / 1000.0) / playbackSpeed.coerceIn(0.5f, 3.0f)
                return ceil(scaledSeconds / 60.0).toInt().coerceAtLeast(1)
            }
            if (paragraphs.isEmpty()) return 0
            val remainingChars = paragraphs
                .drop(currentParagraphIndex.coerceAtLeast(0))
                .sumOf { it.length }
            if (remainingChars <= 0) return 0
            val charsPerMinute = 950f * playbackSpeed.coerceIn(0.5f, 3.0f)
            return ceil(remainingChars / charsPerMinute).toInt().coerceAtLeast(1)
        }
}

class AudioPlayerManager(
    context: Context,
    private val scope: CoroutineScope,
    private val onProgressSync: (bookId: String, chapterId: String, chapterIndex: Int, paragraphIndex: Int, progressPercent: Int, chapterCompleted: Boolean) -> Unit
) : TextToSpeech.OnInitListener, PlaybackServiceDelegate {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null
    private var tts: TextToSpeech? = null
    private var sleepTimerJob: Job? = null

    private var activeUtteranceId: String? = null
    @Volatile
    private var pendingAutoPlayAfterInit = false
    private var noisyReceiverRegistered = false
    private var chapterSequenceCounter = 0L
    private val offlinePathsByChapterId = ConcurrentHashMap<String, String>()
    private val synthesisWaiters = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    @Volatile
    private var ttsInitDeferred = CompletableDeferred<Boolean>()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                scope.launch(Dispatchers.Main) {
                    val cur = _state.value
                    if (cur.isPlaying && !cur.isOfflineAudioMode) {
                        pause()
                    }
                }
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                scope.launch(Dispatchers.Main) {
                    val cur = _state.value
                    if (cur.isPlaying && !cur.isOfflineAudioMode) {
                        pause()
                    }
                }
            }
        }
    }

    init {
        PlaybackCoordinator.delegate = this
        try {
            tts = TextToSpeech(appContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to construct TextToSpeech engine", e)
            _state.update {
                it.copy(
                    ttsReady = false,
                    ttsInitializing = false,
                    ttsError = localizedContext().getString(R.string.tts_error_unavailable)
                )
            }
        }
        try {
            ContextCompat.registerReceiver(
                appContext,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to register becoming-noisy audio receiver", e)
        }
    }

    private fun localizedContext(): Context = ContextCompat.getContextForLanguage(appContext)

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            try {
                configureTtsLanguage(_state.value.languageCode)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId != null) {
                            synthesisWaiters.remove(utteranceId)?.complete(true)
                            if (utteranceId == activeUtteranceId) {
                                scope.launch(Dispatchers.Main) {
                                    handleParagraphFinished()
                                }
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId != null) {
                            synthesisWaiters.remove(utteranceId)?.complete(false)
                            if (utteranceId == activeUtteranceId) {
                                scope.launch(Dispatchers.Main) {
                                    _state.update {
                                        it.copy(
                                            isPlaying = false,
                                            ttsError = localizedContext().getString(R.string.tts_error_playback)
                                        )
                                    }
                                    syncSessionSnapshot()
                                }
                            }
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId != null) {
                            synthesisWaiters.remove(utteranceId)?.complete(false)
                            if (utteranceId == activeUtteranceId) {
                                scope.launch(Dispatchers.Main) {
                                    _state.update {
                                        it.copy(
                                            isPlaying = false,
                                            ttsError = localizedContext().getString(R.string.tts_error_system, errorCode)
                                        )
                                    }
                                    syncSessionSnapshot()
                                }
                            }
                        }
                    }
                })
                _state.update { it.copy(ttsReady = true, ttsInitializing = false, ttsError = null) }
                ttsInitDeferred.complete(true)
                syncSessionSnapshot()
                if (pendingAutoPlayAfterInit) {
                    pendingAutoPlayAfterInit = false
                    scope.launch(Dispatchers.Main) {
                        val current = _state.value
                        if (current.isPlaying && current.paragraphs.isNotEmpty() && !current.isOfflineAudioMode) {
                            speakCurrentParagraph()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error configuring TextToSpeech after init", e)
                pendingAutoPlayAfterInit = false
                ttsInitDeferred.complete(false)
                _state.update {
                    it.copy(
                        ttsReady = false,
                        ttsInitializing = false,
                        isPlaying = false,
                        ttsError = localizedContext().getString(R.string.tts_error_unavailable)
                    )
                }
                syncSessionSnapshot()
            }
        } else {
            Log.w(TAG, "TextToSpeech init failed with status=$status")
            pendingAutoPlayAfterInit = false
            ttsInitDeferred.complete(false)
            _state.update {
                it.copy(
                    ttsReady = false,
                    ttsInitializing = false,
                    isPlaying = false,
                    ttsError = localizedContext().getString(R.string.tts_error_unavailable)
                )
            }
            syncSessionSnapshot()
        }
    }

    fun applyUserAudioSettings(speed: Float, pitch: Float, language: String) {
        val clampedSpeed = speed.coerceIn(0.5f, 3.0f)
        val clampedPitch = pitch.coerceIn(0.5f, 2.0f)
        _state.update {
            it.copy(
                playbackSpeed = clampedSpeed,
                voicePitch = clampedPitch,
                languageCode = language
            )
        }
        runCatching { tts?.setSpeechRate(clampedSpeed) }
        runCatching { tts?.setPitch(clampedPitch) }
        configureTtsLanguage(language)
        if (_state.value.isOfflineAudioMode) {
            PlaybackCoordinator.serviceController?.setOfflinePlaybackParameters(clampedSpeed, clampedPitch)
        }
        syncSessionSnapshot()
    }

    fun updateOfflineChapters(chapterIds: Set<String>, pathsByChapterId: Map<String, String> = emptyMap()) {
        offlinePathsByChapterId.clear()
        pathsByChapterId.forEach { (id, path) ->
            if (path.isNotBlank()) offlinePathsByChapterId[id] = path
        }
        _state.update { current ->
            val currentChapterId = current.currentChapter?.id
            val resolvedPath = currentChapterId?.let { offlinePathsByChapterId[it] }
            val hasFile = !resolvedPath.isNullOrBlank() && File(resolvedPath).let { it.exists() && it.length() > 44L }
            current.copy(
                offlineChapterIds = chapterIds,
                isOfflineAudioMode = hasFile || (currentChapterId != null && chapterIds.contains(currentChapterId) && current.isOfflineAudioMode)
            )
        }
    }

    fun loadAndPlay(
        book: Book,
        chapters: List<Chapter>,
        startChapterIndex: Int = book.currentChapterIndex.toInt(),
        startParagraphIndex: Int = book.currentParagraphIndex.toInt(),
        offlineAudioPath: String? = null
    ) {
        if (chapters.isEmpty()) return
        stopPlaybackInternal()

        val safeChapterIdx = startChapterIndex.coerceIn(0, chapters.lastIndex)
        val chapter = chapters[safeChapterIdx]
        if (!offlineAudioPath.isNullOrBlank()) {
            offlinePathsByChapterId[chapter.id] = offlineAudioPath
        }
        val resolvedPath = offlineAudioPath ?: offlinePathsByChapterId[chapter.id]
        val hasPlayableOfflineWav = !resolvedPath.isNullOrBlank() &&
            File(resolvedPath).let { it.exists() && it.length() > 44L }

        val paragraphs = chapter.paragraphs()
        val safeParagraphIdx = startParagraphIndex.coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
        val wavDurationMs = if (hasPlayableOfflineWav && resolvedPath != null) {
            WavAudioAssembler.readWavDurationMs(File(resolvedPath))
        } else {
            null
        }
        val estimatedTotalMs = wavDurationMs ?: ((chapter.durationSeconds.coerceAtLeast(1L)) * 1000L)
        val estimatedStartMs = if (hasPlayableOfflineWav) {
            TimelineMappingHelper.seekPositionMsForParagraph(paragraphs, safeParagraphIdx, estimatedTotalMs)
        } else {
            0L
        }

        configureTtsLanguage(book.language)
        chapterSequenceCounter++
        _state.update { current ->
            current.copy(
                currentBook = book,
                chapters = chapters,
                currentChapterIndex = safeChapterIdx,
                paragraphs = paragraphs,
                currentParagraphIndex = safeParagraphIdx,
                isPlaying = true,
                isOfflineAudioMode = hasPlayableOfflineWav,
                languageCode = book.language,
                ttsError = null,
                playbackPositionMs = estimatedStartMs,
                totalDurationMs = estimatedTotalMs,
                backgroundServiceActive = true,
                statusAnnouncement = localizedContext().getString(
                    R.string.tts_status_playing,
                    book.title,
                    chapter.title
                )
            )
        }

        startPlaybackEngine(
            hasPlayableOfflineWav = hasPlayableOfflineWav,
            resolvedPath = resolvedPath,
            startPositionMs = estimatedStartMs
        )
    }

    private fun startPlaybackEngine(
        hasPlayableOfflineWav: Boolean,
        resolvedPath: String?,
        startPositionMs: Long
    ) {
        syncSessionSnapshot(offlineFilePathOverride = if (hasPlayableOfflineWav) resolvedPath else null)
        PlaybackCoordinator.startForegroundPlaybackService(appContext)
        val current = _state.value
        if (hasPlayableOfflineWav && resolvedPath != null) {
            abandonPlaybackAudioFocus()
            PlaybackCoordinator.serviceController?.loadOfflineWavAndPlay(
                filePath = resolvedPath,
                startPositionMs = startPositionMs,
                speed = current.playbackSpeed,
                pitch = current.voicePitch
            )
        } else {
            PlaybackCoordinator.serviceController?.switchToTtsSessionMode()
            speakCurrentParagraph()
        }
    }

    fun playPreviewText(title: String, text: String, language: String = "es") {
        val ctx = localizedContext()
        val previewBook = Book(
            id = "preview_scan",
            title = title.ifBlank { ctx.getString(R.string.tts_preview_title) },
            author = ctx.getString(R.string.tts_preview_author),
            coverKey = "scanned",
            sourceType = "SCANNED",
            language = language,
            chapterCount = 1L
        )
        val previewChapter = Chapter(
            id = "preview_ch",
            bookId = "preview_scan",
            chapterNumber = 1L,
            title = ctx.getString(R.string.tts_preview_chapter),
            content = text
        )
        loadAndPlay(previewBook, listOf(previewChapter), 0, 0, null)
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.currentBook == null || current.paragraphs.isEmpty()) return
        if (current.isPlaying) {
            pause()
        } else {
            resumePlayback()
        }
    }

    private fun resumePlayback() {
        val current = _state.value
        if (current.currentBook == null || current.paragraphs.isEmpty()) return
        _state.update {
            it.copy(
                isPlaying = true,
                ttsError = null,
                backgroundServiceActive = true,
                statusAnnouncement = localizedContext().getString(R.string.tts_status_resumed)
            )
        }
        val chId = current.currentChapter?.id
        val offlinePath = chId?.let { offlinePathsByChapterId[it] }
        val hasPlayableOfflineWav = current.isOfflineAudioMode &&
            !offlinePath.isNullOrBlank() &&
            File(offlinePath).let { it.exists() && it.length() > 44L }

        syncSessionSnapshot(offlineFilePathOverride = if (hasPlayableOfflineWav) offlinePath else null)
        PlaybackCoordinator.startForegroundPlaybackService(appContext)
        if (hasPlayableOfflineWav && offlinePath != null) {
            val controller = PlaybackCoordinator.serviceController
            if (controller != null) {
                controller.setOfflinePlayWhenReady(true)
            } else {
                PlaybackCoordinator.startForegroundPlaybackService(appContext)
            }
        } else {
            PlaybackCoordinator.serviceController?.switchToTtsSessionMode()
            speakCurrentParagraph()
        }
    }

    fun pause() {
        pendingAutoPlayAfterInit = false
        activeUtteranceId = null
        runCatching { tts?.stop() }
        abandonPlaybackAudioFocus()
        if (_state.value.isOfflineAudioMode) {
            PlaybackCoordinator.serviceController?.setOfflinePlayWhenReady(false)
        }
        _state.update {
            it.copy(
                isPlaying = false,
                statusAnnouncement = localizedContext().getString(R.string.tts_status_paused)
            )
        }
        syncSessionSnapshot()
        emitProgressSync(chapterCompleted = false)
    }

    fun seekToMs(positionMs: Long) {
        val current = _state.value
        if (!current.isOfflineAudioMode || current.totalDurationMs <= 0L) return
        val clampedMs = positionMs.coerceIn(0L, current.totalDurationMs)
        val estimatedParagraph = TimelineMappingHelper.estimateParagraphIndexForProgress(
            paragraphs = current.paragraphs,
            positionMs = clampedMs,
            durationMs = current.totalDurationMs
        )
        _state.update {
            it.copy(
                playbackPositionMs = clampedMs,
                currentParagraphIndex = estimatedParagraph
            )
        }
        PlaybackCoordinator.serviceController?.seekOfflineTo(clampedMs)
        syncSessionSnapshot()
        emitProgressSync(chapterCompleted = false)
    }

    fun seekByDeltaMs(deltaMs: Long) {
        val current = _state.value
        if (current.isOfflineAudioMode && current.totalDurationMs > 0L) {
            seekToMs(current.playbackPositionMs + deltaMs)
        } else if (deltaMs < 0L) {
            rewindParagraph()
        } else {
            forwardParagraph()
        }
    }

    fun seekToParagraph(index: Int) {
        val current = _state.value
        if (current.paragraphs.isEmpty()) return
        val clamped = index.coerceIn(0, current.paragraphs.lastIndex)
        if (current.isOfflineAudioMode && current.totalDurationMs > 0L) {
            val targetMs = TimelineMappingHelper.seekPositionMsForParagraph(
                paragraphs = current.paragraphs,
                paragraphIndex = clamped,
                durationMs = current.totalDurationMs
            )
            _state.update {
                it.copy(
                    currentParagraphIndex = clamped,
                    playbackPositionMs = targetMs,
                    statusAnnouncement = localizedContext().getString(
                        R.string.tts_status_paragraph,
                        clamped + 1,
                        current.paragraphs.size
                    )
                )
            }
            PlaybackCoordinator.serviceController?.seekOfflineTo(targetMs)
            syncSessionSnapshot()
            emitProgressSync(chapterCompleted = false)
            return
        }

        activeUtteranceId = null
        runCatching { tts?.stop() }
        _state.update {
            it.copy(
                currentParagraphIndex = clamped,
                statusAnnouncement = localizedContext().getString(
                    R.string.tts_status_paragraph,
                    clamped + 1,
                    current.paragraphs.size
                )
            )
        }
        syncSessionSnapshot()
        emitProgressSync(chapterCompleted = false)
        if (_state.value.isPlaying) {
            speakCurrentParagraph()
        }
    }

    fun rewindParagraph() {
        val current = _state.value
        if (current.isOfflineAudioMode && current.totalDurationMs > 0L) {
            seekByDeltaMs(-10_000L)
        } else {
            seekToParagraph(current.currentParagraphIndex - 1)
        }
    }

    fun forwardParagraph() {
        val current = _state.value
        if (current.isOfflineAudioMode && current.totalDurationMs > 0L) {
            if (current.playbackPositionMs + 10_000L < current.totalDurationMs) {
                seekByDeltaMs(10_000L)
            } else if (current.currentChapterIndex < current.chapters.lastIndex) {
                nextChapter()
            } else {
                seekToMs(current.totalDurationMs)
            }
            return
        }
        if (current.currentParagraphIndex < current.paragraphs.lastIndex) {
            seekToParagraph(current.currentParagraphIndex + 1)
        } else {
            nextChapter()
        }
    }

    fun previousChapter() {
        val current = _state.value
        if (current.currentChapterIndex > 0) {
            switchChapter(current.currentChapterIndex - 1)
        } else if (current.isOfflineAudioMode) {
            seekToMs(0L)
        } else {
            seekToParagraph(0)
        }
    }

    fun nextChapter() {
        val current = _state.value
        if (current.currentChapterIndex < current.chapters.lastIndex) {
            switchChapter(current.currentChapterIndex + 1)
        }
    }

    fun switchChapter(chapterIndex: Int, startParagraphIndex: Int = 0) {
        val current = _state.value
        if (chapterIndex !in current.chapters.indices) return
        activeUtteranceId = null
        runCatching { tts?.stop() }

        val chapter = current.chapters[chapterIndex]
        val paragraphs = chapter.paragraphs()
        val safeParagraphIdx = startParagraphIndex.coerceIn(0, (paragraphs.size - 1).coerceAtLeast(0))
        val offlinePath = offlinePathsByChapterId[chapter.id]
        val hasPlayableOfflineWav = !offlinePath.isNullOrBlank() &&
            File(offlinePath).let { it.exists() && it.length() > 44L }
        val wavDurationMs = if (hasPlayableOfflineWav && offlinePath != null) {
            WavAudioAssembler.readWavDurationMs(File(offlinePath))
        } else {
            null
        }
        val estimatedTotalMs = wavDurationMs ?: ((chapter.durationSeconds.coerceAtLeast(1L)) * 1000L)
        val estimatedStartMs = if (hasPlayableOfflineWav) {
            TimelineMappingHelper.seekPositionMsForParagraph(paragraphs, safeParagraphIdx, estimatedTotalMs)
        } else {
            0L
        }

        chapterSequenceCounter++
        _state.update {
            it.copy(
                currentChapterIndex = chapterIndex,
                paragraphs = paragraphs,
                currentParagraphIndex = safeParagraphIdx,
                isPlaying = true,
                isOfflineAudioMode = hasPlayableOfflineWav,
                playbackPositionMs = estimatedStartMs,
                totalDurationMs = estimatedTotalMs,
                backgroundServiceActive = true,
                ttsError = null,
                statusAnnouncement = localizedContext().getString(
                    R.string.tts_status_chapter,
                    chapter.chapterNumber.toInt(),
                    chapter.title
                )
            )
        }
        emitProgressSync(chapterCompleted = false)
        startPlaybackEngine(
            hasPlayableOfflineWav = hasPlayableOfflineWav,
            resolvedPath = offlinePath,
            startPositionMs = estimatedStartMs
        )
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        runCatching { tts?.setSpeechRate(clamped) }
        _state.update {
            it.copy(
                playbackSpeed = clamped,
                statusAnnouncement = localizedContext().getString(
                    R.string.tts_status_speed,
                    "%.2f".format(clamped)
                )
            )
        }
        if (_state.value.isOfflineAudioMode) {
            PlaybackCoordinator.serviceController?.setOfflinePlaybackParameters(clamped, _state.value.voicePitch)
        } else if (_state.value.isPlaying) {
            activeUtteranceId = null
            runCatching { tts?.stop() }
            speakCurrentParagraph()
        }
        syncSessionSnapshot()
    }

    fun setVoicePitch(pitch: Float) {
        val clamped = pitch.coerceIn(0.5f, 2.0f)
        runCatching { tts?.setPitch(clamped) }
        _state.update { it.copy(voicePitch = clamped) }
        if (_state.value.isOfflineAudioMode) {
            PlaybackCoordinator.serviceController?.setOfflinePlaybackParameters(_state.value.playbackSpeed, clamped)
        } else if (_state.value.isPlaying) {
            activeUtteranceId = null
            runCatching { tts?.stop() }
            speakCurrentParagraph()
        }
        syncSessionSnapshot()
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            _state.update {
                it.copy(
                    sleepTimerMinutesRemaining = null,
                    sleepAtEndOfChapter = false,
                    statusAnnouncement = localizedContext().getString(R.string.tts_status_sleep_off)
                )
            }
            return
        }
        _state.update {
            it.copy(
                sleepTimerMinutesRemaining = minutes,
                sleepAtEndOfChapter = false,
                statusAnnouncement = localizedContext().getString(R.string.tts_status_sleep_set, minutes)
            )
        }
        sleepTimerJob = scope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining -= 1
                _state.update { it.copy(sleepTimerMinutesRemaining = if (remaining > 0) remaining else null) }
            }
            pause()
        }
    }

    fun setSleepAtEndOfChapter() {
        sleepTimerJob?.cancel()
        _state.update {
            it.copy(
                sleepTimerMinutesRemaining = null,
                sleepAtEndOfChapter = true,
                statusAnnouncement = localizedContext().getString(R.string.tts_status_sleep_end_chapter)
            )
        }
    }

    fun speakAccessibilityCue(message: String) {
        if (!_state.value.ttsReady || _state.value.isPlaying) return
        runCatching {
            val cueId = "cue_${UUID.randomUUID()}"
            val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceIn(200, 3800)
            tts?.speak(message.take(maxLen), TextToSpeech.QUEUE_FLUSH, null, cueId)
        }.onFailure { err ->
            Log.w(TAG, "speakAccessibilityCue failed", err)
        }
    }

    suspend fun synthesizeChapterToFile(
        text: String,
        language: String,
        targetFile: File,
        onProgress: (Float) -> Unit = {}
    ): Boolean {
        if (!_state.value.ttsReady) {
            if (_state.value.ttsInitializing) {
                val ready = withTimeoutOrNull(5_000L) { ttsInitDeferred.await() } ?: false
                if (!ready || !_state.value.ttsReady) return false
            } else {
                return false
            }
        }
        val engine = tts ?: return false

        val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceIn(500, 3400)
        val chunks = WavAudioAssembler.splitChapterForSynthesis(text, maxChunkChars = minOf(2600, maxLen))
        if (chunks.isEmpty()) return false

        val batchId = UUID.randomUUID().toString()
        val segmentFiles = mutableListOf<File>()
        val mergedTemp = File(appContext.cacheDir, "tts_temp_${batchId}_merged.wav.tmp")

        return try {
            targetFile.parentFile?.mkdirs()
            configureTtsLanguage(language)
            onProgress(0.02f)

            for ((index, chunkText) in chunks.withIndex()) {
                currentCoroutineContext().ensureActive()
                val segFile = File(appContext.cacheDir, "tts_temp_${batchId}_$index.wav.tmp")
                segmentFiles.add(segFile)

                val utteranceId = "synth_${batchId}_$index"
                val deferred = CompletableDeferred<Boolean>()
                synthesisWaiters[utteranceId] = deferred

                val params = Bundle()
                val result = engine.synthesizeToFile(chunkText, params, segFile, utteranceId)
                if (result != TextToSpeech.SUCCESS) {
                    synthesisWaiters.remove(utteranceId)?.complete(false)
                    return false
                }

                val completed = withTimeoutOrNull(SEGMENT_SYNTHESIS_TIMEOUT_MS) { deferred.await() } ?: false
                synthesisWaiters.remove(utteranceId)
                if (!completed || !segFile.exists() || segFile.length() <= 44L) {
                    return false
                }

                val chunkFraction = ((index + 1).toFloat() / chunks.size.toFloat()) * 0.92f
                onProgress(chunkFraction)
            }

            currentCoroutineContext().ensureActive()
            val mergedOk = if (segmentFiles.size == 1) {
                val single = segmentFiles.first()
                if (targetFile.exists()) runCatching { targetFile.delete() }
                single.copyTo(targetFile, overwrite = true)
                targetFile.exists() && targetFile.length() > 44L
            } else {
                val ok = WavAudioAssembler.mergeWavFiles(segmentFiles, mergedTemp)
                if (!ok) {
                    false
                } else {
                    if (targetFile.exists()) runCatching { targetFile.delete() }
                    mergedTemp.copyTo(targetFile, overwrite = true)
                    targetFile.exists() && targetFile.length() > 44L
                }
            }

            if (mergedOk) {
                onProgress(1.0f)
            } else {
                runCatching { targetFile.delete() }
            }
            mergedOk
        } catch (e: CancellationException) {
            runCatching { targetFile.delete() }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "synthesizeChapterToFile failed cleanly", e)
            runCatching { targetFile.delete() }
            false
        } finally {
            segmentFiles.forEach { file ->
                runCatching { if (file.exists()) file.delete() }
            }
            runCatching { if (mergedTemp.exists()) mergedTemp.delete() }
            purgeTempAudioFiles()
        }
    }

    fun purgeTempAudioFiles() {
        runCatching {
            appContext.cacheDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("tts_temp_") || file.name.endsWith(".wav.tmp")) {
                    file.delete()
                }
            }
        }
    }

    fun stopAndClear() {
        sleepTimerJob?.cancel()
        pendingAutoPlayAfterInit = false
        stopPlaybackInternal()
        PlaybackCoordinator.serviceController?.stopForegroundAndReleaseMedia()
        purgeTempAudioFiles()
        val prev = _state.value
        _state.value = PlayerState(
            ttsReady = prev.ttsReady,
            ttsInitializing = prev.ttsInitializing,
            offlineChapterIds = prev.offlineChapterIds,
            playbackSpeed = prev.playbackSpeed,
            voicePitch = prev.voicePitch,
            languageCode = prev.languageCode
        )
        PlaybackCoordinator.updateSnapshot(SessionMetadataSnapshot())
    }

    fun release() {
        sleepTimerJob?.cancel()
        pendingAutoPlayAfterInit = false
        ttsInitDeferred.complete(false)
        synthesisWaiters.values.forEach { it.complete(false) }
        synthesisWaiters.clear()
        stopPlaybackInternal()
        PlaybackCoordinator.serviceController?.stopForegroundAndReleaseMedia()
        if (PlaybackCoordinator.delegate === this) {
            PlaybackCoordinator.delegate = null
        }
        PlaybackCoordinator.updateSnapshot(SessionMetadataSnapshot())
        if (noisyReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        runCatching {
            tts?.setOnUtteranceProgressListener(null)
            tts?.shutdown()
        }
        tts = null
        audioFocusRequest = null
        purgeTempAudioFiles()
    }

    // --- PlaybackServiceDelegate callbacks (from Notification, Lock Screen & ExoPlayer) ---
    override fun onRemotePlay() {
        scope.launch(Dispatchers.Main) {
            if (!_state.value.isPlaying) {
                resumePlayback()
            }
        }
    }

    override fun onRemotePause() {
        scope.launch(Dispatchers.Main) {
            if (_state.value.isPlaying) {
                pause()
            }
        }
    }

    override fun onRemoteSeekToPrevious() {
        scope.launch(Dispatchers.Main) { previousChapter() }
    }

    override fun onRemoteSeekToNext() {
        scope.launch(Dispatchers.Main) { nextChapter() }
    }

    override fun onRemoteSeekBack() {
        scope.launch(Dispatchers.Main) { rewindParagraph() }
    }

    override fun onRemoteSeekForward() {
        scope.launch(Dispatchers.Main) { forwardParagraph() }
    }

    override fun onRemoteSeekToMs(positionMs: Long) {
        scope.launch(Dispatchers.Main) { seekToMs(positionMs) }
    }

    override fun onRemoteSetPlaybackSpeed(speed: Float) {
        scope.launch(Dispatchers.Main) { setPlaybackSpeed(speed) }
    }

    override fun onRemoteStop() {
        scope.launch(Dispatchers.Main) { stopAndClear() }
    }

    override fun onOfflineAudioEnded() {
        scope.launch(Dispatchers.Main) {
            handleChapterPlaybackCompleted()
        }
    }

    override fun onOfflinePlaybackError(message: String) {
        scope.launch(Dispatchers.Main) {
            val current = _state.value
            Log.w(TAG, "Falling back to TTS narration after offline playback error: $message")
            if (current.ttsReady && current.paragraphs.isNotEmpty()) {
                _state.update { it.copy(isOfflineAudioMode = false) }
                PlaybackCoordinator.serviceController?.switchToTtsSessionMode()
                syncSessionSnapshot(offlineFilePathOverride = null)
                speakCurrentParagraph()
            } else {
                _state.update { it.copy(isPlaying = false, ttsError = message) }
                syncSessionSnapshot()
            }
        }
    }

    override fun onOfflinePositionUpdate(positionMs: Long, durationMs: Long, isPlaying: Boolean) {
        scope.launch(Dispatchers.Main) {
            val current = _state.value
            if (!current.isOfflineAudioMode) return@launch
            val effectiveDuration = if (durationMs > 0L) durationMs else current.totalDurationMs
            val estimatedParagraph = TimelineMappingHelper.estimateParagraphIndexForProgress(
                paragraphs = current.paragraphs,
                positionMs = positionMs,
                durationMs = effectiveDuration
            )
            val paragraphChanged = estimatedParagraph != current.currentParagraphIndex
            val playStateChanged = isPlaying != current.isPlaying
            _state.update {
                it.copy(
                    playbackPositionMs = positionMs,
                    totalDurationMs = effectiveDuration,
                    currentParagraphIndex = estimatedParagraph,
                    isPlaying = isPlaying
                )
            }
            if (paragraphChanged || playStateChanged) {
                emitProgressSync(chapterCompleted = false)
            }
        }
    }

    private fun speakCurrentParagraph() {
        val current = _state.value
        val paragraph = current.paragraphs.getOrNull(current.currentParagraphIndex)
        if (paragraph == null) {
            pendingAutoPlayAfterInit = false
            _state.update { it.copy(isPlaying = false) }
            syncSessionSnapshot()
            return
        }
        if (!current.ttsReady) {
            if (current.ttsInitializing) {
                pendingAutoPlayAfterInit = true
                syncSessionSnapshot()
                return
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    ttsError = localizedContext().getString(R.string.tts_error_unavailable)
                )
            }
            syncSessionSnapshot()
            return
        }

        try {
            requestPlaybackAudioFocus()
            tts?.setSpeechRate(current.playbackSpeed)
            tts?.setPitch(current.voicePitch)

            val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceIn(500, 3800)
            val safeUtteranceText = paragraph.take(maxLen)
            val utteranceId = "utt_${UUID.randomUUID()}"
            activeUtteranceId = utteranceId
            val result = tts?.speak(safeUtteranceText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                activeUtteranceId = null
                abandonPlaybackAudioFocus()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        ttsError = localizedContext().getString(R.string.tts_error_start)
                    )
                }
            }
            syncSessionSnapshot()
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected TTS playback failure", e)
            activeUtteranceId = null
            abandonPlaybackAudioFocus()
            _state.update {
                it.copy(
                    isPlaying = false,
                    ttsError = localizedContext().getString(R.string.tts_error_playback)
                )
            }
            syncSessionSnapshot()
        }
    }

    private fun handleParagraphFinished() {
        val current = _state.value
        if (!current.isPlaying || current.isOfflineAudioMode) return
        if (current.currentParagraphIndex < current.paragraphs.lastIndex) {
            val nextIdx = current.currentParagraphIndex + 1
            _state.update { it.copy(currentParagraphIndex = nextIdx) }
            emitProgressSync(chapterCompleted = false)
            speakCurrentParagraph()
        } else {
            handleChapterPlaybackCompleted()
        }
    }

    private fun handleChapterPlaybackCompleted() {
        val current = _state.value
        emitProgressSync(chapterCompleted = true)
        if (current.sleepAtEndOfChapter) {
            abandonPlaybackAudioFocus()
            PlaybackCoordinator.serviceController?.setOfflinePlayWhenReady(false)
            _state.update {
                it.copy(
                    isPlaying = false,
                    sleepAtEndOfChapter = false,
                    statusAnnouncement = localizedContext().getString(R.string.tts_status_sleep_off)
                )
            }
            syncSessionSnapshot()
        } else if (current.currentChapterIndex < current.chapters.lastIndex) {
            switchChapter(current.currentChapterIndex + 1)
        } else {
            abandonPlaybackAudioFocus()
            PlaybackCoordinator.serviceController?.setOfflinePlayWhenReady(false)
            _state.update {
                it.copy(
                    isPlaying = false,
                    statusAnnouncement = localizedContext().getString(
                        R.string.tts_status_finished,
                        current.currentBook?.title.orEmpty()
                    )
                )
            }
            syncSessionSnapshot()
        }
    }

    private fun syncSessionSnapshot(offlineFilePathOverride: String? = null) {
        val current = _state.value
        val book = current.currentBook
        val chapter = current.currentChapter
        if (book == null || chapter == null) {
            PlaybackCoordinator.updateSnapshot(SessionMetadataSnapshot())
            return
        }
        val path = offlineFilePathOverride
            ?: if (current.isOfflineAudioMode) offlinePathsByChapterId[chapter.id] else null
        PlaybackCoordinator.updateSnapshot(
            SessionMetadataSnapshot(
                mediaId = "${book.id}_${chapter.id}",
                bookTitle = book.title,
                author = book.author,
                chapterTitle = chapter.title,
                coverKey = book.coverKey,
                isOfflineFile = current.isOfflineAudioMode && !path.isNullOrBlank(),
                offlineFilePath = path,
                isPlaying = current.isPlaying,
                isBuffering = current.isPlaying && !current.ttsReady && current.ttsInitializing && !current.isOfflineAudioMode,
                positionMs = current.playbackPositionMs,
                durationMs = current.totalDurationMs,
                playbackSpeed = current.playbackSpeed,
                voicePitch = current.voicePitch,
                hasPrevious = current.currentChapterIndex > 0,
                hasNext = current.currentChapterIndex < current.chapters.lastIndex,
                chapterSequenceToken = chapterSequenceCounter
            )
        )
        if (!current.isOfflineAudioMode) {
            PlaybackCoordinator.serviceController?.notifyTtsStateChanged()
        }
    }

    private fun emitProgressSync(chapterCompleted: Boolean) {
        val current = _state.value
        val book = current.currentBook ?: return
        val chapter = current.currentChapter ?: return
        if (book.id == "preview_scan") return

        onProgressSync(
            book.id,
            chapter.id,
            current.currentChapterIndex,
            current.currentParagraphIndex,
            current.overallProgressPercent,
            chapterCompleted
        )
    }

    private fun configureTtsLanguage(languageCode: String) {
        runCatching {
            val resolvedTag = AppLanguageManager.resolvedTtsLanguageTag(languageCode)
            val locale = Locale.forLanguageTag(resolvedTag)
            val res = tts?.setLanguage(locale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.getDefault())
            }
        }.onFailure { err ->
            Log.w(TAG, "Unable to set TTS language=$languageCode", err)
        }
    }

    private fun stopPlaybackInternal() {
        activeUtteranceId = null
        runCatching { tts?.stop() }
        abandonPlaybackAudioFocus()
        if (_state.value.isOfflineAudioMode) {
            PlaybackCoordinator.serviceController?.setOfflinePlayWhenReady(false)
        }
    }

    private fun requestPlaybackAudioFocus() {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(focusChangeListener)
                    .build()
                    .also { audioFocusRequest = it }
                manager.requestAudioFocus(request)
            } else {
                @Suppress("DEPRECATION")
                manager.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    private fun abandonPlaybackAudioFocus() {
        val manager = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                manager.abandonAudioFocus(focusChangeListener)
            }
        }
    }

    private companion object {
        const val TAG = "AudioPlayerManager"
        const val SEGMENT_SYNTHESIS_TIMEOUT_MS = 25_000L
    }
}
