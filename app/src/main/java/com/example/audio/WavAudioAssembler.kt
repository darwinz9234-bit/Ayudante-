package com.example.audio

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlin.math.roundToLong

data class WavAudioInfo(
    val audioFormat: Int,
    val numChannels: Int,
    val sampleRate: Int,
    val byteRate: Int,
    val blockAlign: Int,
    val bitsPerSample: Int,
    val dataOffset: Long,
    val dataSize: Long
) {
    fun matchesFormat(other: WavAudioInfo): Boolean =
        audioFormat == other.audioFormat &&
            numChannels == other.numChannels &&
            sampleRate == other.sampleRate &&
            bitsPerSample == other.bitsPerSample
}

object WavAudioAssembler {

    const val DEFAULT_SYNTHESIS_CHUNK_CHARS = 2600
    private const val IO_BUFFER_SIZE = 8192

    fun splitChapterForSynthesis(
        text: String,
        maxChunkChars: Int = DEFAULT_SYNTHESIS_CHUNK_CHARS
    ): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val safeMax = maxChunkChars.coerceIn(400, 3600)
        if (clean.length <= safeMax) return listOf(clean)

        val chunks = mutableListOf<String>()
        val rawParagraphs = clean
            .split(Regex("\\n\\s*\\n|\\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val currentBatch = StringBuilder()
        fun flushBatch() {
            if (currentBatch.isNotEmpty()) {
                val built = currentBatch.toString().trim()
                if (built.isNotEmpty()) chunks.add(built)
                currentBatch.clear()
            }
        }

        for (para in rawParagraphs) {
            if (para.length > safeMax) {
                flushBatch()
                splitSingleLongBlock(para, safeMax).forEach { sub ->
                    if (sub.isNotBlank()) chunks.add(sub)
                }
            } else if (currentBatch.isEmpty()) {
                currentBatch.append(para)
            } else if (currentBatch.length + 2 + para.length <= safeMax) {
                currentBatch.append("\n\n").append(para)
            } else {
                flushBatch()
                currentBatch.append(para)
            }
        }
        flushBatch()
        return chunks
    }

    private fun splitSingleLongBlock(block: String, maxChars: Int): List<String> {
        val slices = mutableListOf<String>()
        var start = 0
        while (start < block.length) {
            val remaining = block.length - start
            if (remaining <= maxChars) {
                val tail = block.substring(start).trim()
                if (tail.isNotEmpty()) slices.add(tail)
                break
            }
            val endLimit = start + maxChars
            var splitAt = -1
            val minSentence = start + (maxChars / 2)
            for (i in endLimit - 1 downTo minSentence) {
                val c = block[i]
                if (c == '.' || c == '!' || c == '?' || c == ';') {
                    splitAt = i + 1
                    break
                }
            }
            if (splitAt <= start) {
                val minWord = start + (maxChars / 3)
                for (i in endLimit downTo minWord) {
                    if (block[i].isWhitespace()) {
                        splitAt = i
                        break
                    }
                }
            }
            if (splitAt <= start) {
                splitAt = endLimit
            }
            val slice = block.substring(start, splitAt).trim()
            if (slice.isNotEmpty()) slices.add(slice)
            start = splitAt
            while (start < block.length && block[start].isWhitespace()) {
                start++
            }
        }
        return slices
    }

    fun parseWavHeader(file: File): WavAudioInfo? {
        if (!file.exists() || file.length() < 44L) return null
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val riff = ByteArray(12)
                if (raf.read(riff) != 12) return null
                if (riff[0] != 'R'.code.toByte() ||
                    riff[1] != 'I'.code.toByte() ||
                    riff[2] != 'F'.code.toByte() ||
                    riff[3] != 'F'.code.toByte()
                ) return null
                if (riff[8] != 'W'.code.toByte() ||
                    riff[9] != 'A'.code.toByte() ||
                    riff[10] != 'V'.code.toByte() ||
                    riff[11] != 'E'.code.toByte()
                ) return null

                var audioFormat = 1
                var numChannels = 1
                var sampleRate = 22050
                var byteRate = 44100
                var blockAlign = 2
                var bitsPerSample = 16
                var foundFmt = false
                var dataOffset = -1L
                var dataSize = 0L

                val fileLen = raf.length()
                val headerBuf = ByteArray(8)
                while (raf.filePointer + 8 <= fileLen) {
                    if (raf.read(headerBuf) != 8) break
                    val chunkId = String(headerBuf, 0, 4, Charsets.US_ASCII)
                    val chunkSize = readLeInt(headerBuf, 4).toLong() and 0xFFFFFFFFL
                    val chunkStart = raf.filePointer

                    when (chunkId) {
                        "fmt " -> {
                            if (chunkSize >= 16L && chunkStart + 16L <= fileLen) {
                                val fmtBytes = ByteArray(16)
                                raf.readFully(fmtBytes)
                                audioFormat = readLeShort(fmtBytes, 0)
                                numChannels = readLeShort(fmtBytes, 2)
                                sampleRate = readLeInt(fmtBytes, 4)
                                byteRate = readLeInt(fmtBytes, 8)
                                blockAlign = readLeShort(fmtBytes, 12)
                                bitsPerSample = readLeShort(fmtBytes, 14)
                                foundFmt = true
                            }
                        }

                        "data" -> {
                            dataOffset = chunkStart
                            dataSize = chunkSize.coerceAtMost(fileLen - chunkStart)
                            break
                        }
                    }
                    // RIFF chunks are padded to even byte boundaries
                    val nextOffset = chunkStart + chunkSize + (chunkSize and 1L)
                    if (nextOffset <= chunkStart || nextOffset > fileLen) break
                    raf.seek(nextOffset)
                }

                if (!foundFmt || dataOffset < 0L || dataSize <= 0L || sampleRate <= 0 || numChannels <= 0 || bitsPerSample <= 0) {
                    return null
                }
                WavAudioInfo(
                    audioFormat = audioFormat,
                    numChannels = numChannels,
                    sampleRate = sampleRate,
                    byteRate = byteRate,
                    blockAlign = blockAlign,
                    bitsPerSample = bitsPerSample,
                    dataOffset = dataOffset,
                    dataSize = dataSize
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    fun calculateDurationMs(info: WavAudioInfo): Long {
        if (info.dataSize <= 0L) return 0L
        val computedByteRate = info.sampleRate.toLong() *
            info.numChannels.coerceAtLeast(1).toLong() *
            (info.bitsPerSample.coerceAtLeast(8) / 8).toLong()
        val effectiveByteRate = if (info.byteRate > 0) info.byteRate.toLong() else computedByteRate
        if (effectiveByteRate <= 0L) return 0L
        return ((info.dataSize * 1000L) / effectiveByteRate).coerceAtLeast(1L)
    }

    fun readWavDurationMs(file: File): Long? {
        val info = parseWavHeader(file) ?: return null
        val duration = calculateDurationMs(info)
        return duration.takeIf { it > 0L }
    }

    fun mergeWavFiles(chunkFiles: List<File>, outputFile: File): Boolean {
        val parsed = chunkFiles.mapNotNull { file ->
            parseWavHeader(file)?.let { info -> file to info }
        }
        if (parsed.isEmpty()) return false

        val baseInfo = parsed.first().second
        val compatible = parsed.filter { (_, info) -> info.matchesFormat(baseInfo) }
        val totalPcmBytes = compatible.sumOf { (_, info) -> info.dataSize }
        if (totalPcmBytes <= 0L) return false

        val parent = outputFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        val stagingFile = File(parent ?: outputFile.absoluteFile.parentFile, "${outputFile.name}.merging.tmp")
        return try {
            BufferedOutputStream(FileOutputStream(stagingFile), IO_BUFFER_SIZE).use { out ->
                out.write(buildStandardHeader(baseInfo, totalPcmBytes))
                val buffer = ByteArray(IO_BUFFER_SIZE)
                for ((file, info) in compatible) {
                    BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE).use { input ->
                        var skipped = 0L
                        while (skipped < info.dataOffset) {
                            val step = input.skip(info.dataOffset - skipped)
                            if (step <= 0L) {
                                if (input.read() < 0) break
                                skipped++
                            } else {
                                skipped += step
                            }
                        }
                        var remaining = info.dataSize
                        while (remaining > 0L) {
                            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                            val read = input.read(buffer, 0, toRead)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            remaining -= read
                        }
                    }
                }
                out.flush()
            }

            if (outputFile.exists()) {
                outputFile.delete()
            }
            if (!stagingFile.renameTo(outputFile)) {
                stagingFile.copyTo(outputFile, overwrite = true)
                stagingFile.delete()
            }
            outputFile.exists() && outputFile.length() > 44L
        } catch (_: Exception) {
            stagingFile.delete()
            false
        } finally {
            if (stagingFile.exists()) {
                stagingFile.delete()
            }
        }
    }

    private fun buildStandardHeader(info: WavAudioInfo, dataByteCount: Long): ByteArray {
        val header = ByteArray(44)
        val riffChunkSize = (36L + dataByteCount).coerceAtMost(0xFFFFFFFFL).toInt()
        val dataSizeInt = dataByteCount.coerceAtMost(0xFFFFFFFFL).toInt()

        // "RIFF"
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        writeLeInt(header, 4, riffChunkSize)
        // "WAVEfmt "
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte()
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        writeLeInt(header, 16, 16) // PCM fmt chunk length
        writeLeShort(header, 20, info.audioFormat)
        writeLeShort(header, 22, info.numChannels)
        writeLeInt(header, 24, info.sampleRate)
        writeLeInt(header, 28, info.byteRate)
        writeLeShort(header, 32, info.blockAlign)
        writeLeShort(header, 34, info.bitsPerSample)
        // "data"
        header[36] = 'd'.code.toByte()
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        writeLeInt(header, 40, dataSizeInt)
        return header
    }

    private fun readLeShort(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)

    private fun readLeInt(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)

    private fun writeLeShort(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun writeLeInt(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value ushr 24) and 0xFF).toByte()
    }
}

object TimelineMappingHelper {

    fun estimateParagraphIndexForProgress(
        paragraphs: List<String>,
        positionMs: Long,
        durationMs: Long
    ): Int {
        if (paragraphs.isEmpty()) return 0
        if (durationMs <= 0L || positionMs <= 0L) return 0
        if (positionMs >= durationMs) return paragraphs.lastIndex

        val weights = paragraphs.map { it.length.coerceAtLeast(1) }
        val totalWeight = weights.sum().coerceAtLeast(1)
        val targetWeight = ((positionMs.toDouble() / durationMs.toDouble()) * totalWeight).roundToLong()

        var cumulative = 0L
        for (i in paragraphs.indices) {
            cumulative += weights[i]
            if (cumulative >= targetWeight) return i
        }
        return paragraphs.lastIndex
    }

    fun seekPositionMsForParagraph(
        paragraphs: List<String>,
        paragraphIndex: Int,
        durationMs: Long
    ): Long {
        if (paragraphs.isEmpty() || durationMs <= 0L) return 0L
        val safeIdx = paragraphIndex.coerceIn(0, paragraphs.lastIndex)
        if (safeIdx == 0) return 0L

        val weights = paragraphs.map { it.length.coerceAtLeast(1) }
        val totalWeight = weights.sum().coerceAtLeast(1)
        val precedingWeight = weights.take(safeIdx).sum()
        return ((precedingWeight.toDouble() / totalWeight.toDouble()) * durationMs)
            .roundToLong()
            .coerceIn(0L, (durationMs - 250L).coerceAtLeast(0L))
    }

    fun formatElapsedMs(millis: Long): String {
        val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }
}
