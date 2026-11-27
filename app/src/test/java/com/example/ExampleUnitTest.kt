package com.example

import com.example.ai.SupportAssistantHelper
import com.example.audio.PlayerState
import com.example.audio.TimelineMappingHelper
import com.example.audio.WavAudioAssembler
import com.example.billing.DonationUiState
import com.example.billing.SupportCatalogHelper
import com.example.data.model.Book
import com.example.data.model.BookSearchHelper
import com.example.data.model.Chapter
import com.example.data.model.PublicDomainCatalog
import com.example.data.model.ThemeMode
import com.example.i18n.AppLanguageManager
import com.example.security.MonthlyUpdateHelper
import com.example.security.PlayUpdateStatus
import com.example.ui.theme.DisplayComfortHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class ExampleUnitTest {
  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun publicDomainCatalog_hasValidChaptersAndParagraphs() {
    val books = PublicDomainCatalog.books
    assertTrue(books.isNotEmpty())
    books.forEach { book ->
      assertTrue(book.chapters.isNotEmpty())
      book.chapters.forEach { ch ->
        val chapterModel = Chapter(
          chapterNumber = ch.chapterNumber.toLong(),
          title = ch.title,
          content = ch.content,
          durationSeconds = ch.durationSeconds
        )
        assertTrue(chapterModel.paragraphs().isNotEmpty())
      }
    }
  }

  @Test
  fun themeMode_safeDeserializationFallsBackToDark() {
    assertEquals(ThemeMode.HIGH_CONTRAST, ThemeMode.fromRaw("HIGH_CONTRAST"))
    assertEquals(ThemeMode.LIGHT, ThemeMode.fromRaw("LIGHT"))
    assertEquals(ThemeMode.DARK, ThemeMode.fromRaw("UNKNOWN_VALUE"))
  }

  @Test
  fun appLanguageManager_supportsAllTwelveLanguagesAndSystemFallback() {
    assertEquals(12, AppLanguageManager.supportedLanguages.size)
    assertEquals("system", AppLanguageManager.normalizeCode(null))
    assertEquals("system", AppLanguageManager.normalizeCode("system"))
    assertEquals("zh-CN", AppLanguageManager.normalizeCode("zh-Hans-CN"))
    assertEquals("en", AppLanguageManager.normalizeCode("en_GB"))
    assertEquals("pt", AppLanguageManager.normalizeCode("pt-PT"))
    assertEquals("ja-JP", AppLanguageManager.resolvedTtsLanguageTag("ja"))
    assertEquals("ar-SA", AppLanguageManager.resolvedTtsLanguageTag("ar"))
    assertEquals("hi-IN", AppLanguageManager.resolvedTtsLanguageTag("hi"))
  }

  @Test
  fun playUpdateStatus_safeDeserialization() {
    assertEquals(PlayUpdateStatus.DOWNLOADED, PlayUpdateStatus.fromRaw("DOWNLOADED"))
    assertEquals(PlayUpdateStatus.UPDATE_AVAILABLE, PlayUpdateStatus.fromRaw("UPDATE_AVAILABLE"))
    assertEquals(PlayUpdateStatus.UP_TO_DATE, PlayUpdateStatus.fromRaw("INVALID_STATUS"))
  }

  @Test
  fun playerState_calculatesReadingProgressAcrossChapters() {
    val ch1 = Chapter(id = "c1", chapterNumber = 1L, title = "One", content = "A\nB")
    val ch2 = Chapter(id = "c2", chapterNumber = 2L, title = "Two", content = "C\nD")
    val stateMid = PlayerState(
      chapters = listOf(ch1, ch2),
      currentChapterIndex = 0,
      paragraphs = ch1.paragraphs(),
      currentParagraphIndex = 0
    )
    assertEquals(0.5f, stateMid.chapterProgressFraction, 0.001f)
    assertEquals(25, stateMid.overallProgressPercent)

    val stateEnd = PlayerState(
      chapters = listOf(ch1, ch2),
      currentChapterIndex = 1,
      paragraphs = ch2.paragraphs(),
      currentParagraphIndex = 1
    )
    assertEquals(1.0f, stateEnd.chapterProgressFraction, 0.001f)
    assertEquals(100, stateEnd.overallProgressPercent)
  }

  @Test
  fun bookSearchHelper_parsesAndDeduplicatesTagsAccentInsensitively() {
    val parsed = BookSearchHelper.parseTagsInput(" #Clásico, poesia , CLASICO ; aventura ")
    assertEquals(listOf("Clásico", "poesia", "aventura"), parsed)
  }

  @Test
  fun bookAndCatalogSearch_matchesTitleAuthorCategoryTagsAccentInsensitively() {
    val book = Book(
      id = "b1",
      title = "Fábulas de Esopo",
      author = "Esopo",
      category = "Sabiduría clásica",
      tags = listOf("fábulas", "moraleja"),
      favorite = true
    )
    assertTrue(book.matches("fabulas"))
    assertTrue(book.matches("moraleja"))
    assertTrue(book.matches("", "Sabiduria clasica"))
    assertFalse(book.matches("quijote"))
    assertFalse(book.matches("", "Poesía"))

    val catalogBook = PublicDomainCatalog.books.first { it.catalogId == "rimas_y_leyendas" }
    assertTrue(catalogBook.matches("poesia"))
    assertTrue(catalogBook.matches("becquer", "Poesía y misterio"))
    assertFalse(catalogBook.matches("selva"))
  }

  @Test
  fun supportCatalog_startsAtOneDollarAndEnforcesMinimumAmount() {
    val tiers = SupportCatalogHelper.tiers
    assertTrue(tiers.isNotEmpty())
    assertEquals(1, tiers.first().amountUsd)
    assertTrue(tiers.all { SupportCatalogHelper.isValidDonationAmount(it.amountUsd) })
    assertEquals(tiers.sortedBy { it.amountUsd }, tiers)
    assertFalse(SupportCatalogHelper.isValidDonationAmount(0))
    assertFalse(SupportCatalogHelper.isValidDonationAmount(-5))
    assertTrue(SupportCatalogHelper.isValidDonationAmount(1))
    assertTrue(SupportCatalogHelper.isValidDonationAmount(25))

    val defaultState = DonationUiState()
    assertEquals(1, defaultState.selectedTier().amountUsd)
    assertEquals("$1 USD", defaultState.priceLabelFor(tiers.first()))
    val localized = defaultState.copy(storePricesByProductId = mapOf("vozlibro_support_1" to "€0,99"))
    assertEquals("€0,99", localized.priceLabelFor(tiers.first()))
  }

  @Test
  fun supportAssistantHelper_parsesStructuredJsonAndBuildsSafeEscalation() {
    assertEquals("https://paypal.me/SantiagoZanabria", SupportAssistantHelper.PAYPAL_URL)
    assertEquals("darwinz9234@gmail.com", SupportAssistantHelper.DEVELOPER_EMAIL)
    assertEquals("gemini-3.8-flash", SupportAssistantHelper.SUPPORT_MODEL_NAME)

    val resolved = SupportAssistantHelper.parseStructuredReply(
      """{"reply":"Ve a Escáner y elige una imagen.","canResolve":true,"escalationReason":null}"""
    )
    assertTrue(resolved.canResolve)
    assertEquals("Ve a Escáner y elige una imagen.", resolved.reply)
    assertEquals("", resolved.escalationReason)

    val escalated = SupportAssistantHelper.parseStructuredReply(
      """{"reply":"Te conecto con \"soporte\".\nPulsa el botón.","canResolve":false,"escalationReason":"Error técnico persistente"}"""
    )
    assertFalse(escalated.canResolve)
    assertEquals("Te conecto con \"soporte\".\nPulsa el botón.", escalated.reply)
    assertEquals("Error técnico persistente", escalated.escalationReason)

    val body = SupportAssistantHelper.buildEscalationBody(
      topic = "  Error técnico  ",
      lastUserQuery = "La reproducción se detiene"
    )
    assertTrue(body.contains("Tema: Error técnico"))
    assertTrue(body.contains("Consulta: La reproducción se detiene"))
    assertTrue(body.contains("no incluyas contraseñas"))
  }

  @Test
  fun displayComfortHelper_clampsAndProtectsEyesWithinSafeAlphaBounds() {
    assertEquals(0f, DisplayComfortHelper.clampWarmth(-0.4f), 0.001f)
    assertEquals(1f, DisplayComfortHelper.clampWarmth(2.5f), 0.001f)
    assertEquals(0f, DisplayComfortHelper.clampAntiGlare(-1f), 0.001f)
    assertEquals(1f, DisplayComfortHelper.clampAntiGlare(1.8f), 0.001f)

    assertEquals(0f, DisplayComfortHelper.warmFilterAlpha(false, 0.8f), 0.001f)
    assertEquals(0.18f, DisplayComfortHelper.warmFilterAlpha(true, 1.0f), 0.001f)
    assertEquals(0f, DisplayComfortHelper.antiGlareAlpha(false, 0.8f), 0.001f)
    assertEquals(0.28f, DisplayComfortHelper.antiGlareAlpha(true, 1.0f), 0.001f)
  }

  @Test
  fun monthlyUpdateHelper_checksThirtyDayScheduleAccurately() {
    val thirtyDays = 30L * 24L * 60L * 60L * 1000L
    assertEquals(thirtyDays, MonthlyUpdateHelper.THIRTY_DAYS_MILLIS)

    val now = 1_750_000_000_000L
    assertTrue(MonthlyUpdateHelper.isMonthlyCheckDue(0L, now))
    assertFalse(MonthlyUpdateHelper.isMonthlyCheckDue(now - thirtyDays + 1000L, now))
    assertTrue(MonthlyUpdateHelper.isMonthlyCheckDue(now - thirtyDays, now))
    assertEquals(now + thirtyDays, MonthlyUpdateHelper.computeNextCheckEpochMs(now))
  }

  @Test
  fun expandedPublicDomainCatalog_containsNineUniqueClassicBooksAndRemainingTimeWorks() {
    val books = PublicDomainCatalog.books
    assertEquals(9, books.size)
    assertEquals(9, books.map { it.catalogId }.distinct().size)
    assertTrue(books.any { it.catalogId == "veinte_mil_leguas" && it.matches("julio verne") })
    assertTrue(books.any { it.catalogId == "alicia_maravillas" && it.matches("alicia") })

    val ch = Chapter(id = "c1", chapterNumber = 1L, title = "Cap 1", content = "a".repeat(1900))
    val state = PlayerState(
      chapters = listOf(ch),
      currentChapterIndex = 0,
      paragraphs = ch.paragraphs(),
      currentParagraphIndex = 0,
      playbackSpeed = 1.0f
    )
    assertTrue(state.estimatedRemainingMinutes >= 2)
    assertTrue(state.ttsInitializing)
  }

  @Test
  fun longChapterParagraph_splitsCleanlyBelowTtsLimitWithoutLosingText() {
    val sentence = "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, vivía un hidalgo. "
    val longBody = sentence.repeat(60) // ~4800 chars with zero line breaks
    val chapter = Chapter(id = "long", chapterNumber = 1L, title = "Largo", content = longBody)
    val chunks = chapter.paragraphs()

    assertTrue(chunks.size >= 4)
    assertTrue(chunks.all { it.isNotBlank() && it.length <= Chapter.MAX_PARAGRAPH_CHARS })
    assertTrue(chunks.first().endsWith("."))

    // Wordless string stress test
    val solidBlock = "x".repeat(4200)
    val solidChunks = Chapter.splitLongParagraph(solidBlock)
    assertEquals(3, solidChunks.size)
    assertTrue(solidChunks.all { it.length <= Chapter.MAX_PARAGRAPH_CHARS })
    assertEquals(4200, solidChunks.sumOf { it.length })

    assertEquals("gemini-3.5-flash-lite", SupportAssistantHelper.SUPPORT_FALLBACK_MODEL_NAME)
  }

  @Test
  fun wavAudioAssembler_splitsLongChapterAndMergesCompatibleChunksWithJunkHeader() {
    val longChapter = buildString {
      repeat(50) { idx ->
        append("Capítulo de dominio público número ").append(idx + 1)
          .append(". En el vasto océano el capitán observaba las estrellas en calma.\n\n")
      }
    }
    val chunks = WavAudioAssembler.splitChapterForSynthesis(longChapter, maxChunkChars = 900)
    assertTrue(chunks.size >= 4)
    assertTrue(chunks.all { it.isNotBlank() && it.length <= 900 })

    val chunk1 = tempFolder.newFile("seg1.wav")
    val chunk2 = tempFolder.newFile("seg2.wav")
    val merged = File(tempFolder.root, "chapter_full.wav")

    val pcm1 = ByteArray(400) { (it % 120).toByte() }
    val pcm2 = ByteArray(640) { ((it * 3) % 120).toByte() }
    chunk1.writeBytes(buildSyntheticPcmWav(pcm1, includeJunkSubchunk = false))
    chunk2.writeBytes(buildSyntheticPcmWav(pcm2, includeJunkSubchunk = true))

    val ok = WavAudioAssembler.mergeWavFiles(listOf(chunk1, chunk2), merged)
    assertTrue(ok)
    assertTrue(merged.exists())

    val mergedInfo = WavAudioAssembler.parseWavHeader(merged)
    assertNotNull(mergedInfo)
    assertEquals((pcm1.size + pcm2.size).toLong(), mergedInfo!!.dataSize)
    assertEquals(44L + pcm1.size + pcm2.size, merged.length())

    val mergedPcm = merged.readBytes().copyOfRange(44, merged.length().toInt())
    assertTrue((pcm1 + pcm2).contentEquals(mergedPcm))
  }

  @Test
  fun timelineMappingHelper_andOfflinePlayerState_mapProgressAccurately() {
    val paragraphs = listOf("Uno", "Dos tres cuatro", "Cinco seis siete ocho nueve diez")
    assertEquals(0, TimelineMappingHelper.estimateParagraphIndexForProgress(paragraphs, 0L, 10_000L))
    assertEquals(2, TimelineMappingHelper.estimateParagraphIndexForProgress(paragraphs, 9_500L, 10_000L))

    val midSeek = TimelineMappingHelper.seekPositionMsForParagraph(paragraphs, 1, 10_000L)
    assertTrue(midSeek in 1L..5000L)

    assertEquals("00:05", TimelineMappingHelper.formatElapsedMs(5_400L))
    assertEquals("02:05", TimelineMappingHelper.formatElapsedMs(125_000L))
    assertEquals("1:01:05", TimelineMappingHelper.formatElapsedMs(3_665_000L))

    val offlineState = PlayerState(
      chapters = listOf(Chapter(id = "c1", chapterNumber = 1L, title = "I", content = "A\nB")),
      currentChapterIndex = 0,
      paragraphs = paragraphs,
      currentParagraphIndex = 0,
      isOfflineAudioMode = true,
      playbackPositionMs = 30_000L,
      totalDurationMs = 120_000L,
      playbackSpeed = 1.5f
    )
    assertEquals(0.25f, offlineState.effectiveProgressFraction, 0.001f)
    assertEquals(25, offlineState.overallProgressPercent)
    assertEquals(1, offlineState.estimatedRemainingMinutes)
  }

  @Test
  fun wavAudioAssembler_calculatesAccurateWavDurationAndRejectsZeroByteRate() {
    val pcm88200 = ByteArray(88200)
    val wavFile = tempFolder.newFile("duration_2s.wav")
    wavFile.writeBytes(buildSyntheticPcmWav(pcm88200, includeJunkSubchunk = false))

    val durationMs = WavAudioAssembler.readWavDurationMs(wavFile)
    assertEquals(2000L, durationMs)

    val invalidInfo = com.example.audio.WavAudioInfo(
      audioFormat = 1,
      numChannels = 1,
      sampleRate = 0,
      byteRate = 0,
      blockAlign = 2,
      bitsPerSample = 16,
      dataOffset = 44L,
      dataSize = 88200L
    )
    assertEquals(0L, WavAudioAssembler.calculateDurationMs(invalidInfo))

    val brokenFile = tempFolder.newFile("broken.wav")
    brokenFile.writeBytes(byteArrayOf(1, 2, 3, 4))
    assertNull(WavAudioAssembler.readWavDurationMs(brokenFile))
  }

  @Test
  fun supportAssistantHelper_detectsPrivacyQueriesAndBlocksSensitivePii() {
    assertTrue(SupportAssistantHelper.isPrivacyPolicyQuery("Muéstrame la política de privacidad"))
    assertTrue(SupportAssistantHelper.isPrivacyPolicyQuery("Cómo manejan la seguridad y privacidad?"))
    assertTrue(SupportAssistantHelper.isPrivacyPolicyQuery("Ver términos"))
    assertFalse(SupportAssistantHelper.isPrivacyPolicyQuery("¿Cómo descargo un capítulo offline?"))

    assertTrue(SupportAssistantHelper.containsSensitivePiiOrPrivateText("Mi correo es usuario@dominio.com"))
    assertTrue(SupportAssistantHelper.containsSensitivePiiOrPrivateText("Llámame al +34 612 345 678"))
    assertTrue(SupportAssistantHelper.containsSensitivePiiOrPrivateText("Tarjeta 4532 1234 5678 9012"))
    assertTrue(SupportAssistantHelper.containsSensitivePiiOrPrivateText("contraseña: mipassword123"))
    assertFalse(SupportAssistantHelper.containsSensitivePiiOrPrivateText("¿Cómo escucho el capítulo 2 de Don Quijote?"))
  }

  private fun buildSyntheticPcmWav(pcm: ByteArray, includeJunkSubchunk: Boolean): ByteArray {
    val baos = ByteArrayOutputStream()
    val extraJunkSize = if (includeJunkSubchunk) 12 else 0 // 8-byte chunk header + 4-byte payload
    val riffPayloadSize = 4 + 24 + extraJunkSize + 8 + pcm.size

    fun writeLeShort(v: Int) {
      baos.write(v and 0xFF)
      baos.write((v ushr 8) and 0xFF)
    }
    fun writeLeInt(v: Int) {
      baos.write(v and 0xFF)
      baos.write((v ushr 8) and 0xFF)
      baos.write((v ushr 16) and 0xFF)
      baos.write((v ushr 24) and 0xFF)
    }

    baos.write("RIFF".toByteArray(Charsets.US_ASCII))
    writeLeInt(riffPayloadSize)
    baos.write("WAVE".toByteArray(Charsets.US_ASCII))
    baos.write("fmt ".toByteArray(Charsets.US_ASCII))
    writeLeInt(16)
    writeLeShort(1)
    writeLeShort(1)
    writeLeInt(22050)
    writeLeInt(44100)
    writeLeShort(2)
    writeLeShort(16)
    if (includeJunkSubchunk) {
      baos.write("JUNK".toByteArray(Charsets.US_ASCII))
      writeLeInt(4)
      writeLeInt(0)
    }
    baos.write("data".toByteArray(Charsets.US_ASCII))
    writeLeInt(pcm.size)
    baos.write(pcm)
    return baos.toByteArray()
  }
}
