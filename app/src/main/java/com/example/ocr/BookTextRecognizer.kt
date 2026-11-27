package com.example.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

object BookTextRecognizer {
    private const val TAG = "BookTextRecognizer"
    private const val MAX_OCR_DIMENSION = 2400

    fun createCameraImageUri(context: Context): Uri {
        val imageFile = File(context.cacheDir, "book_scan_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            imageFile
        )
    }

    suspend fun extractTextFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        val localized = ContextCompat.getContextForLanguage(context)
        var bitmapForOcr: Bitmap? = null
        try {
            bitmapForOcr = decodeDownsampledOrientedBitmapIfOversized(context, uri)
            val image = if (bitmapForOcr != null) {
                InputImage.fromBitmap(bitmapForOcr, 0)
            } else {
                InputImage.fromFilePath(context, uri)
            }

            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val visionText = try {
                recognizer.process(image).await()
            } finally {
                runCatching { recognizer.close() }
            }

            val blocks = visionText.textBlocks
                .sortedWith(compareBy({ it.boundingBox?.top ?: 0 }, { it.boundingBox?.left ?: 0 }))
                .map { block ->
                    block.lines.joinToString(" ") { it.text.trim() }
                        .replace(Regex("-\\s+"), "")
                        .replace(Regex("\\s{2,}"), " ")
                        .trim()
                }
                .filter { it.isNotBlank() }

            val combined = blocks.joinToString("\n\n").trim()
            if (combined.isBlank()) {
                throw IllegalStateException(localized.getString(R.string.msg_ocr_empty_error))
            }
            Result.success(combined)
        } catch (e: CancellationException) {
            throw e
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "OOM while running OCR on image", oom)
            Result.failure(IllegalStateException(localized.getString(R.string.msg_ocr_error), oom))
        } catch (e: Exception) {
            Log.w(TAG, "OCR failed cleanly", e)
            Result.failure(e)
        } finally {
            runCatching { bitmapForOcr?.recycle() }
            // Remove temporary camera file immediately after OCR so captured pages do not remain cached
            if (uri.authority == "${context.packageName}.fileprovider") {
                val fileName = uri.lastPathSegment
                if (!fileName.isNullOrBlank() && fileName.startsWith("book_scan_")) {
                    runCatching { File(context.cacheDir, fileName).delete() }
                }
            }
        }
    }

    private fun decodeDownsampledOrientedBitmapIfOversized(context: Context, uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val longestSide = max(bounds.outWidth, bounds.outHeight)
            if (longestSide <= MAX_OCR_DIMENSION || bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return null
            }

            var inSampleSize = 1
            while ((longestSide / inSampleSize) > MAX_OCR_DIMENSION) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null

            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            applyExifTransformIfNeeded(decoded, orientation)
        } catch (e: Exception) {
            Log.d(TAG, "Downsampled bitmap pre-decode skipped, falling back to fromFilePath: ${e.message}")
            null
        }
    }

    private fun applyExifTransformIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated !== bitmap) {
                bitmap.recycle()
            }
            rotated
        } catch (_: OutOfMemoryError) {
            bitmap
        }
    }
}
