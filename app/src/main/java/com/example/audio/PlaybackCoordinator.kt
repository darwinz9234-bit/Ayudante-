package com.example.audio

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap

data class SessionMetadataSnapshot(
    val mediaId: String = "",
    val bookTitle: String = "",
    val author: String = "",
    val chapterTitle: String = "",
    val coverKey: String = "classic",
    val isOfflineFile: Boolean = false,
    val offlineFilePath: String? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val hasPrevious: Boolean = false,
    val hasNext: Boolean = false,
    val chapterSequenceToken: Long = 0L
)

interface PlaybackServiceDelegate {
    fun onRemotePlay()
    fun onRemotePause()
    fun onRemoteSeekToPrevious()
    fun onRemoteSeekToNext()
    fun onRemoteSeekBack()
    fun onRemoteSeekForward()
    fun onRemoteSeekToMs(positionMs: Long)
    fun onRemoteSetPlaybackSpeed(speed: Float)
    fun onRemoteStop()
    fun onOfflineAudioEnded()
    fun onOfflinePlaybackError(message: String)
    fun onOfflinePositionUpdate(positionMs: Long, durationMs: Long, isPlaying: Boolean)
}

interface PlaybackServiceController {
    fun loadOfflineWavAndPlay(
        filePath: String,
        startPositionMs: Long,
        speed: Float,
        pitch: Float
    )

    fun seekOfflineTo(positionMs: Long)
    fun setOfflinePlayWhenReady(playWhenReady: Boolean)
    fun setOfflinePlaybackParameters(speed: Float, pitch: Float)
    fun switchToTtsSessionMode()
    fun notifyTtsStateChanged()
    fun stopForegroundAndReleaseMedia()
}

object PlaybackCoordinator {
    private const val TAG = "PlaybackCoordinator"

    @Volatile
    var delegate: PlaybackServiceDelegate? = null

    @Volatile
    var serviceController: PlaybackServiceController? = null

    private val _sessionSnapshot = MutableStateFlow(SessionMetadataSnapshot())
    val sessionSnapshot: StateFlow<SessionMetadataSnapshot> = _sessionSnapshot.asStateFlow()

    private val artworkCache = ConcurrentHashMap<String, ByteArray>()

    fun updateSnapshot(snapshot: SessionMetadataSnapshot) {
        _sessionSnapshot.value = snapshot
    }

    fun startForegroundPlaybackService(context: Context) {
        val appContext = context.applicationContext
        try {
            val intent = Intent(appContext, VozLibroPlaybackService::class.java)
            ContextCompat.startForegroundService(appContext, intent)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start foreground playback service", e)
        }
    }

    fun getCoverArtworkBytes(context: Context, coverKey: String): ByteArray? {
        artworkCache[coverKey]?.let { return it }
        return try {
            val drawableRes = when (coverKey) {
                "classic" -> R.drawable.img_cover_classic
                "nature" -> R.drawable.img_cover_nature
                "poetry" -> R.drawable.img_cover_poetry
                else -> null
            }
            val bitmap: Bitmap = if (drawableRes != null) {
                val decoded = BitmapFactory.decodeResource(context.resources, drawableRes)
                if (decoded != null) {
                    Bitmap.createScaledBitmap(decoded, 256, 256, true)
                } else {
                    renderScannedFallbackBitmap()
                }
            } else {
                renderScannedFallbackBitmap()
            }

            val bytes = ByteArrayOutputStream().use { baos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                baos.toByteArray()
            }
            if (bytes.isNotEmpty()) {
                artworkCache[coverKey] = bytes
            }
            bytes
        } catch (e: Exception) {
            Log.w(TAG, "Failed generating cover artwork bytes", e)
            null
        }
    }

    private fun renderScannedFallbackBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                intArrayOf(0xFF563A14.toInt(), 0xFF1E1A16.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF4B860.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        canvas.drawRoundRect(36f, 36f, 220f, 220f, 28f, 28f, accentPaint)
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFE0B2.toInt()
            strokeWidth = 10f
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(72f, 96f, 184f, 96f, linePaint)
        canvas.drawLine(72f, 128f, 184f, 128f, linePaint)
        canvas.drawLine(72f, 160f, 152f, 160f, linePaint)
        return bmp
    }
}
