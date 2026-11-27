package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.PlayerState
import com.example.audio.TimelineMappingHelper
import com.example.data.model.Bookmark
import com.example.ui.components.BookArtwork
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    playerState: PlayerState,
    bookmarks: List<Bookmark> = emptyList(),
    hapticsEnabled: Boolean,
    eyeCareEnabled: Boolean = true,
    onToggleEyeCare: () -> Unit = {},
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onRewindParagraph: () -> Unit,
    onForwardParagraph: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSelectChapter: (Int) -> Unit,
    onSeekParagraph: (Int) -> Unit,
    onSeekToMs: (Long) -> Unit = {},
    onChangeSpeed: (Float) -> Unit,
    onChangePitch: (Float) -> Unit = {},
    onSetSleepTimer: (Int?) -> Unit,
    onSetSleepAtEndOfChapter: () -> Unit = {},
    onAddBookmark: (String) -> Unit = {},
    onDeleteBookmark: (bookId: String, bookmarkId: String) -> Unit = { _, _ -> },
    onJumpToBookmark: (chapterIndex: Int, paragraphIndex: Int) -> Unit = { _, _ -> }
) {
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    var showChaptersDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSleepDialog by remember { mutableStateOf(false) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var showBookmarksDialog by remember { mutableStateOf(false) }

    val isActiveParagraphOffscreen by remember(playerState.currentParagraphIndex, playerState.paragraphs.size) {
        derivedStateOf {
            if (playerState.paragraphs.isEmpty()) return@derivedStateOf false
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf false
            visible.none { it.index == playerState.currentParagraphIndex }
        }
    }

    DisposableEffect(view, playerState.isPlaying) {
        view.keepScreenOn = playerState.isPlaying
        onDispose {
            view.keepScreenOn = false
        }
    }

    LaunchedEffect(playerState.currentParagraphIndex, playerState.currentChapterIndex) {
        if (playerState.paragraphs.isNotEmpty()) {
            listState.animateScrollToItem(playerState.currentParagraphIndex)
        }
    }

    val book = playerState.currentBook
    val chapter = playerState.currentChapter

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = book?.title ?: stringResource(R.string.player_title_fallback),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (chapter != null) {
                            Text(
                                text = chapter.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.player_back_cd)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleEyeCare,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("player_eyecare_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RemoveRedEye,
                            contentDescription = if (eyeCareEnabled) {
                                stringResource(R.string.eyecare_disable_cd)
                            } else {
                                stringResource(R.string.eyecare_enable_cd)
                            },
                            tint = if (eyeCareEnabled) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    val canBookmark = book != null && book.id.isNotBlank() && book.id != "preview_scan"
                    if (canBookmark) {
                        IconButton(
                            onClick = { showAddBookmarkDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_add_bookmark_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = stringResource(R.string.player_add_bookmark_cd)
                            )
                        }
                        IconButton(
                            onClick = { showBookmarksDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_bookmarks_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmarks,
                                contentDescription = stringResource(R.string.player_bookmarks_cd)
                            )
                        }
                    }
                    if (playerState.chapters.size > 1) {
                        IconButton(
                            onClick = { showChaptersDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("player_chapters_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                contentDescription = stringResource(R.string.player_chapters_cd)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (book == null || chapter == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.player_empty), style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
            ) {
            // Live TalkBack announcement banner & metadata strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                BookArtwork(
                    coverKey = book.coverKey,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    cornerRadius = 10.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.player_paragraph_indicator,
                                playerState.currentParagraphIndex + 1,
                                playerState.paragraphs.size.coerceAtLeast(1)
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val chapterPillModifier = if (playerState.chapters.size > 1) {
                            Modifier
                                .clickable(role = Role.Button) { showChaptersDialog = true }
                                .testTag("player_overall_progress")
                        } else {
                            Modifier.testTag("player_overall_progress")
                        }
                        Text(
                            text = stringResource(
                                R.string.player_book_progress,
                                playerState.currentChapterIndex + 1,
                                playerState.chapters.size.coerceAtLeast(1),
                                playerState.overallProgressPercent
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (playerState.chapters.size > 1) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = chapterPillModifier
                        )
                    }
                    val modeLabel = if (playerState.isOfflineAudioMode) {
                        stringResource(R.string.player_offline_active)
                    } else {
                        stringResource(R.string.player_sync_active)
                    }
                    val backgroundSuffix = if (playerState.backgroundServiceActive) {
                        " · ${stringResource(R.string.player_background_active)}"
                    } else {
                        ""
                    }
                    val remainingMins = playerState.estimatedRemainingMinutes
                    val statusLine = if (remainingMins > 0) {
                        stringResource(R.string.player_mode_and_remaining, modeLabel + backgroundSuffix, remainingMins)
                    } else {
                        modeLabel + backgroundSuffix
                    }
                    Text(
                        text = statusLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (playerState.isOfflineAudioMode) {
                    Icon(
                        imageVector = Icons.Rounded.OfflinePin,
                        contentDescription = stringResource(R.string.player_offline_cd),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            if (!playerState.ttsReady && playerState.ttsInitializing && playerState.ttsError == null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.player_tts_initializing),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }
            }

            if (playerState.ttsError != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = playerState.ttsError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Synchronized read-along paragraph stream with jump-back pill
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 56.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(playerState.paragraphs) { index, paragraph ->
                        val isActive = index == playerState.currentParagraphIndex
                        val paragraphActionLabel = stringResource(R.string.player_read_from_paragraph, index + 1)
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (isActive) 2.dp else 1.dp,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (isActive || !playerState.isPlaying) 1f else 0.78f)
                                .testTag("player_paragraph_$index")
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = paragraphActionLabel,
                                    onClick = {
                                        if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSeekParagraph(index)
                                    }
                                )
                        ) {
                            Text(
                                text = paragraph,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isActiveParagraphOffscreen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                ) {
                    AssistChip(
                        onClick = {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch {
                                listState.animateScrollToItem(playerState.currentParagraphIndex)
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.MyLocation,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = stringResource(R.string.player_jump_to_active_btn),
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("player_jump_active_chip")
                    )
                }
            }

            // Tactile Accessible Playback Deck
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 8.dp,
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (playerState.isOfflineAudioMode && playerState.totalDurationMs > 0L) {
                        val totalMs = playerState.totalDurationMs
                        var isScrubbing by remember(chapter.id) { mutableStateOf(false) }
                        var scrubFraction by remember(chapter.id) { mutableStateOf(0f) }
                        val liveFraction = (playerState.playbackPositionMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
                        val displayedFraction = if (isScrubbing) scrubFraction else liveFraction
                        val displayedPosMs = if (isScrubbing) (scrubFraction * totalMs).roundToLong() else playerState.playbackPositionMs
                        val sliderCd = stringResource(R.string.player_timeline_slider_cd)

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Slider(
                                value = displayedFraction,
                                onValueChange = { next ->
                                    isScrubbing = true
                                    scrubFraction = next.coerceIn(0f, 1f)
                                },
                                onValueChangeFinished = {
                                    val targetMs = (scrubFraction * totalMs).roundToLong()
                                    isScrubbing = false
                                    onSeekToMs(targetMs)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("player_timeline_slider")
                                    .semantics {
                                        contentDescription = sliderCd
                                    }
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = TimelineMappingHelper.formatElapsedMs(displayedPosMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = TimelineMappingHelper.formatElapsedMs(totalMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LinearProgressIndicator(
                            progress = { playerState.chapterProgressFraction },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPreviousChapter()
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("player_prev_chapter")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.player_prev_chapter_cd)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRewindParagraph()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .testTag("player_rewind")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay10,
                                contentDescription = stringResource(R.string.player_rewind_cd),
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        val playStateText = if (playerState.isPlaying) {
                            stringResource(R.string.player_state_playing)
                        } else {
                            stringResource(R.string.player_state_paused)
                        }
                        FilledIconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePlayPause()
                            },
                            shape = CircleShape,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .size(76.dp)
                                .testTag("player_play_pause")
                                .semantics {
                                    stateDescription = playStateText
                                }
                        ) {
                            Icon(
                                imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playerState.isPlaying) {
                                    stringResource(R.string.player_pause_cd)
                                } else {
                                    stringResource(R.string.player_play_cd)
                                },
                                modifier = Modifier.size(40.dp)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onForwardParagraph()
                            },
                            modifier = Modifier
                                .size(56.dp)
                                .testTag("player_forward")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward10,
                                contentDescription = stringResource(R.string.player_forward_cd),
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        FilledTonalIconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNextChapter()
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .testTag("player_next_chapter")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = stringResource(R.string.player_next_chapter_cd)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            onClick = { showSpeedDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_speed_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        R.string.player_speed_btn,
                                        "%.2f".format(playerState.playbackSpeed)
                                    ),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }

                        val sleepActive = playerState.sleepTimerMinutesRemaining != null || playerState.sleepAtEndOfChapter
                        Surface(
                            onClick = { showSleepDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            color = if (sleepActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (sleepActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_sleep_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Bedtime,
                                    contentDescription = null,
                                    tint = if (sleepActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        playerState.sleepAtEndOfChapter -> stringResource(R.string.player_sleep_end_chapter_short)
                                        playerState.sleepTimerMinutesRemaining != null -> stringResource(
                                            R.string.player_sleep_minutes,
                                            playerState.sleepTimerMinutesRemaining
                                        )
                                        else -> stringResource(R.string.player_sleep_timer_btn)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (sleepActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showSpeedDialog) {
        val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text(stringResource(R.string.player_speed_dialog_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    speeds.forEach { speed ->
                        val active = kotlin.math.abs(playerState.playbackSpeed - speed) < 0.05f
                        Surface(
                            onClick = {
                                onChangeSpeed(speed)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${speed}x" + if (speed == 1.0f) stringResource(R.string.player_speed_normal_suffix) else "",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    var isDraggingPitch by remember { mutableStateOf(false) }
                    var pitchDraft by remember(playerState.voicePitch) { mutableStateOf(playerState.voicePitch) }
                    val displayedPitch = if (isDraggingPitch) pitchDraft else playerState.voicePitch

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.profile_pitch_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${"%.1f".format(displayedPitch)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = displayedPitch,
                        onValueChange = { newPitch ->
                            isDraggingPitch = true
                            pitchDraft = ((newPitch * 10f).roundToInt() / 10f).coerceIn(0.7f, 1.5f)
                        },
                        onValueChangeFinished = {
                            isDraggingPitch = false
                            onChangePitch(pitchDraft)
                        },
                        valueRange = 0.7f..1.5f,
                        steps = 7,
                        modifier = Modifier.testTag("player_pitch_slider")
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedDialog = false }) { Text(stringResource(R.string.common_close)) }
            }
        )
    }

    if (showSleepDialog) {
        val options = listOf<Int?>(null, 10, 15, 30, 60)
        AlertDialog(
            onDismissRequest = { showSleepDialog = false },
            title = { Text(stringResource(R.string.player_sleep_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { mins ->
                        val active = if (mins == null) {
                            playerState.sleepTimerMinutesRemaining == null && !playerState.sleepAtEndOfChapter
                        } else {
                            !playerState.sleepAtEndOfChapter && playerState.sleepTimerMinutesRemaining == mins
                        }
                        Surface(
                            onClick = {
                                onSetSleepTimer(mins)
                                showSleepDialog = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = mins?.let { stringResource(R.string.player_sleep_stop_in, it) }
                                    ?: stringResource(R.string.player_sleep_off),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            onSetSleepAtEndOfChapter()
                            showSleepDialog = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (playerState.sleepAtEndOfChapter) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_sleep_end_chapter_option")
                    ) {
                        Text(
                            text = stringResource(R.string.player_sleep_end_chapter),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (playerState.sleepAtEndOfChapter) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepDialog = false }) { Text(stringResource(R.string.common_close)) }
            }
        )
    }

    if (showChaptersDialog) {
        AlertDialog(
            onDismissRequest = { showChaptersDialog = false },
            title = { Text(stringResource(R.string.player_chapters_dialog_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    playerState.chapters.forEachIndexed { idx, ch ->
                        val isCurrent = idx == playerState.currentChapterIndex
                        Surface(
                            onClick = {
                                onSelectChapter(idx)
                                showChaptersDialog = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${ch.chapterNumber}. ${ch.title}",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showChaptersDialog = false }) { Text(stringResource(R.string.common_close)) }
            }
        )
    }

    if (showAddBookmarkDialog && book != null && chapter != null) {
        var noteDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBookmarkDialog = false },
            title = { Text(stringResource(R.string.player_bookmark_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(
                            R.string.detail_bookmark_pos,
                            chapter.chapterNumber.toInt(),
                            playerState.currentParagraphIndex + 1
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        label = { Text(stringResource(R.string.player_bookmark_note_label)) },
                        placeholder = { Text(stringResource(R.string.player_bookmark_note_placeholder)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("player_bookmark_note_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddBookmark(noteDraft.trim())
                        showAddBookmarkDialog = false
                    },
                    modifier = Modifier.testTag("player_bookmark_confirm_button")
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBookmarkDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showBookmarksDialog && book != null) {
        AlertDialog(
            onDismissRequest = { showBookmarksDialog = false },
            title = { Text(stringResource(R.string.player_bookmarks_list_title)) },
            text = {
                if (bookmarks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.player_bookmarks_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        bookmarks.forEach { bm ->
                            val targetChIdx = playerState.chapters.indexOfFirst { it.id == bm.chapterId }
                                .takeIf { it >= 0 }
                                ?: (bm.chapterNumber.toInt() - 1).coerceIn(0, playerState.chapters.lastIndex.coerceAtLeast(0))
                            Surface(
                                onClick = {
                                    onJumpToBookmark(targetChIdx, bm.paragraphIndex.toInt())
                                    showBookmarksDialog = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("player_bookmark_item_${bm.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.detail_bookmark_pos,
                                                bm.chapterNumber.toInt(),
                                                bm.paragraphIndex.toInt() + 1
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (bm.note.isNotBlank()) {
                                            Text(
                                                text = bm.note,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        if (bm.snippet.isNotBlank()) {
                                            Text(
                                                text = bm.snippet,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onDeleteBookmark(book.id, bm.id) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.detail_bookmark_delete_cd)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBookmarksDialog = false }) { Text(stringResource(R.string.common_close)) }
            }
        )
    }
}
