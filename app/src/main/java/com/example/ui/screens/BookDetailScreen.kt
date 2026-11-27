package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.OfflineChapterEntity
import com.example.data.model.Book
import com.example.data.model.BookSearchHelper
import com.example.data.model.Bookmark
import com.example.data.model.Chapter
import com.example.data.model.UiState
import com.example.ui.components.BookArtwork
import com.example.ui.components.formatDurationMinutes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailScreen(
    book: Book?,
    chaptersState: UiState<List<Chapter>>,
    bookmarksState: UiState<List<Bookmark>> = UiState.Success(emptyList()),
    offlineChapters: List<OfflineChapterEntity>,
    downloadingChapterIds: Set<String>,
    downloadProgressByChapterId: Map<String, Float> = emptyMap(),
    hapticsEnabled: Boolean,
    onBack: () -> Unit,
    onToggleFavorite: (Book) -> Unit = {},
    onUpdateOrganization: (bookId: String, category: String, tags: List<String>) -> Unit = { _, _, _ -> },
    onPlayBook: (Book, Int) -> Unit,
    onPlayFromBookmark: (Book, Int, Int) -> Unit = { b, ch, _ -> onPlayBook(b, ch) },
    onDeleteBookmark: (bookId: String, bookmarkId: String) -> Unit = { _, _ -> },
    onDownloadChapter: (Book, Chapter) -> Unit,
    onCancelDownload: (String) -> Unit = {},
    onDownloadAll: (Book, List<Chapter>) -> Unit,
    onRemoveOfflineChapter: (String) -> Unit,
    onEditChapter: (bookId: String, chapterId: String, title: String, content: String) -> Unit,
    onDeleteBook: (Book) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showOrgDialog by remember { mutableStateOf(false) }
    var editingChapter by remember { mutableStateOf<Chapter?>(null) }

    val offlineIds = remember(offlineChapters) {
        offlineChapters.map { it.chapterId }.toSet()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.detail_topbar_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("book_detail_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.detail_back_cd)
                        )
                    }
                },
                actions = {
                    if (book != null) {
                        IconButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite(book)
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("book_detail_favorite")
                        ) {
                            Icon(
                                imageVector = if (book.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = stringResource(R.string.detail_favorite_cd),
                                tint = if (book.favorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("book_detail_delete")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = stringResource(R.string.detail_delete_cd)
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
        if (book == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.detail_not_found), style = MaterialTheme.typography.titleMedium)
            }
            return@Scaffold
        }

        val chapters = (chaptersState as? UiState.Success)?.data.orEmpty()
        val bookmarks = (bookmarksState as? UiState.Success)?.data.orEmpty()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    BookArtwork(
                        coverKey = book.coverKey,
                        contentDescription = stringResource(R.string.detail_cover_cd, book.title),
                        modifier = Modifier.size(width = 104.dp, height = 142.dp),
                        cornerRadius = 16.dp
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = book.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = book.author,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(
                                R.string.detail_meta,
                                book.chapterCount.toInt(),
                                formatDurationMinutes(book.totalDurationSeconds)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LinearProgressIndicator(
                            progress = { (book.progressPercent / 100f).coerceIn(0f, 1f) },
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                        Text(
                            text = stringResource(R.string.detail_progress_percent, book.progressPercent.toInt()),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (book.synopsis.isNotBlank()) {
                item {
                    Text(
                        text = book.synopsis,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Label,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.detail_org_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(
                                onClick = { showOrgDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("book_detail_edit_org")
                            ) {
                                Text(stringResource(R.string.detail_org_edit_btn))
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = book.category.ifBlank { stringResource(R.string.detail_no_category) },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        if (book.tags.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(book.tags) { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onPlayBook(book, book.currentChapterIndex.toInt())
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .testTag("book_detail_play_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (book.progressPercent > 0) {
                                stringResource(R.string.detail_continue_btn)
                            } else {
                                stringResource(R.string.detail_play_btn)
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (chapters.isNotEmpty()) {
                        val allOffline = chapters.all { offlineIds.contains(it.id) }
                        val isBatchDownloading = chapters.any { downloadingChapterIds.contains(it.id) }
                        OutlinedButton(
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDownloadAll(book, chapters)
                            },
                            enabled = !allOffline && !isBatchDownloading,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("book_detail_download_all")
                        ) {
                            if (isBatchDownloading) {
                                val doneCount = chapters.count { offlineIds.contains(it.id) }
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${stringResource(R.string.detail_download_all_btn)} ($doneCount/${chapters.size})",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            } else {
                                Icon(
                                    imageVector = if (allOffline) Icons.Rounded.OfflinePin else Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = if (allOffline) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (allOffline) {
                                        stringResource(R.string.detail_all_offline_btn)
                                    } else {
                                        stringResource(R.string.detail_download_all_btn)
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            if (bookmarks.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.detail_bookmarks_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                items(bookmarks, key = { it.id }) { bm ->
                    val targetChapterIndex = chapters.indexOfFirst { it.id == bm.chapterId }
                        .takeIf { it >= 0 }
                        ?: (bm.chapterNumber.toInt() - 1).coerceAtLeast(0)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_bookmark_${bm.id}")
                            .clickable(role = Role.Button) {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPlayFromBookmark(book, targetChapterIndex, bm.paragraphIndex.toInt())
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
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
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("delete_bookmark_${bm.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.detail_bookmark_delete_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.detail_chapters_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
            }

            when (chaptersState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        Text(
                            text = chaptersState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                is UiState.Success -> {
                    itemsIndexed(chapters, key = { _, ch -> ch.id }) { index, chapter ->
                        val isOffline = offlineIds.contains(chapter.id)
                        val isDownloading = downloadingChapterIds.contains(chapter.id)
                        val downloadProgress = downloadProgressByChapterId[chapter.id]
                        val chBase = stringResource(R.string.detail_chapter_cd, chapter.chapterNumber.toInt(), chapter.title)
                        val chCompleted = if (chapter.completed) stringResource(R.string.detail_chapter_completed_cd) else ""
                        val chOffline = if (isOffline) stringResource(R.string.detail_chapter_offline_cd) else ""
                        val chDescription = chBase + chCompleted + chOffline
                        val chListenLabel = stringResource(R.string.detail_listen_chapter_label, chapter.title)
                        val durationText = formatDurationMinutes(chapter.durationSeconds)
                        val statusSuffix = when {
                            isDownloading -> {
                                val pct = ((downloadProgress ?: 0.02f) * 100f).toInt().coerceIn(1, 100)
                                stringResource(R.string.detail_downloading_percent, pct)
                            }
                            isOffline -> stringResource(R.string.detail_offline_suffix)
                            else -> ""
                        }

                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chapter_card_${chapter.chapterNumber}")
                                .semantics {
                                    contentDescription = chDescription
                                }
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = chListenLabel,
                                    onClick = { onPlayBook(book, index) }
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (chapter.completed) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (chapter.completed) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        } else {
                                            Text(
                                                text = "${chapter.chapterNumber}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = chapter.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = durationText + statusSuffix,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = when {
                                            isDownloading -> MaterialTheme.colorScheme.primary
                                            isOffline -> MaterialTheme.colorScheme.tertiary
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }

                                IconButton(
                                    onClick = { editingChapter = chapter },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("edit_chapter_${chapter.chapterNumber}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = stringResource(R.string.detail_edit_chapter_cd, chapter.title),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (isDownloading) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { (downloadProgress ?: 0.05f).coerceIn(0.02f, 1f) },
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                        IconButton(
                                            onClick = {
                                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onCancelDownload(chapter.id)
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("cancel_download_${chapter.chapterNumber}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.detail_cancel_download_cd, chapter.title),
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                } else {
                                    IconButton(
                                        onClick = {
                                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (isOffline) {
                                                onRemoveOfflineChapter(chapter.id)
                                            } else {
                                                onDownloadChapter(book, chapter)
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("download_chapter_${chapter.chapterNumber}")
                                    ) {
                                        Icon(
                                            imageVector = if (isOffline) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                                            contentDescription = if (isOffline) {
                                                stringResource(R.string.detail_remove_offline_cd, chapter.title)
                                            } else {
                                                stringResource(R.string.detail_download_chapter_cd, chapter.title)
                                            },
                                            tint = if (isOffline) {
                                                MaterialTheme.colorScheme.tertiary
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(90.dp)) }
        }
        }
    }

    if (showDeleteConfirm && book != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.detail_delete_dialog_title)) },
            text = { Text(stringResource(R.string.detail_delete_dialog_body, book.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteBook(book)
                    }
                ) {
                    Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    if (showOrgDialog && book != null) {
        var categoryDraft by remember(book.id, book.category) { mutableStateOf(book.category) }
        var tagsDraft by remember(book.id, book.tags) { mutableStateOf(book.tags.joinToString(", ")) }
        AlertDialog(
            onDismissRequest = { showOrgDialog = false },
            title = { Text(stringResource(R.string.detail_org_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = categoryDraft,
                        onValueChange = { categoryDraft = it },
                        label = { Text(stringResource(R.string.detail_category_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("org_category_input")
                    )
                    OutlinedTextField(
                        value = tagsDraft,
                        onValueChange = { tagsDraft = it },
                        label = { Text(stringResource(R.string.detail_tags_label)) },
                        placeholder = { Text(stringResource(R.string.detail_tags_placeholder)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("org_tags_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateOrganization(
                            book.id,
                            categoryDraft.trim(),
                            BookSearchHelper.parseTagsInput(tagsDraft)
                        )
                        showOrgDialog = false
                    },
                    modifier = Modifier.testTag("org_save_button")
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showOrgDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }

    val chapterToEdit = editingChapter
    if (chapterToEdit != null && book != null) {
        var titleDraft by remember(chapterToEdit.id) { mutableStateOf(chapterToEdit.title) }
        var contentDraft by remember(chapterToEdit.id) { mutableStateOf(chapterToEdit.content) }
        AlertDialog(
            onDismissRequest = { editingChapter = null },
            title = { Text(stringResource(R.string.detail_edit_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = titleDraft,
                        onValueChange = { titleDraft = it },
                        label = { Text(stringResource(R.string.detail_edit_title_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = contentDraft,
                        onValueChange = { contentDraft = it },
                        label = { Text(stringResource(R.string.detail_edit_content_label)) },
                        minLines = 5,
                        maxLines = 10,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEditChapter(book.id, chapterToEdit.id, titleDraft, contentDraft)
                        editingChapter = null
                    }
                ) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editingChapter = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}
