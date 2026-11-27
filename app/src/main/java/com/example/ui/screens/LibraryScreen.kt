package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.annotation.StringRes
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
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.ui.components.BookArtwork
import com.example.ui.components.formatDurationMinutes

private enum class LibraryFilter(@StringRes val labelRes: Int) {
    ALL(R.string.library_filter_all),
    FAVORITES(R.string.library_filter_favorites),
    SCANNED(R.string.library_filter_scanned),
    OFFLINE(R.string.library_filter_offline)
}

private enum class LibrarySortOption(@StringRes val labelRes: Int) {
    RECENT(R.string.library_sort_recent),
    TITLE(R.string.library_sort_title),
    PROGRESS(R.string.library_sort_progress),
    FAVORITES_FIRST(R.string.library_sort_favorites)
}

@Composable
fun LibraryScreen(
    booksState: UiState<List<Book>>,
    offlineChapters: List<OfflineChapterEntity>,
    themeMode: ThemeMode,
    hapticsEnabled: Boolean,
    userDisplayName: String,
    userEmail: String?,
    onSwitchGoogleAccount: () -> Unit,
    onSignOut: () -> Unit,
    onToggleDarkMode: () -> Unit = {},
    onToggleHighContrast: () -> Unit,
    onToggleFavorite: (Book) -> Unit = {},
    onOpenBook: (Book) -> Unit,
    onPlayBook: (Book) -> Unit,
    onGoToExplore: () -> Unit,
    onGoToScanner: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(LibraryFilter.ALL) }
    var selectedSort by remember { mutableStateOf(LibrarySortOption.RECENT) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val offlineCountByBook = remember(offlineChapters) {
        offlineChapters.groupingBy { it.bookId }.eachCount()
    }

    val allLoadedBooks = (booksState as? UiState.Success)?.data.orEmpty()
    val categories = remember(allLoadedBooks) {
        allLoadedBooks
            .mapNotNull { it.category.trim().takeIf { cat -> cat.isNotBlank() } }
            .distinctBy { BookSearchHelper.normalize(it) }
    }
    val sortedFilteredBooks = remember(
        allLoadedBooks,
        selectedFilter,
        selectedSort,
        searchQuery,
        selectedCategory,
        offlineCountByBook
    ) {
        val baseBooks = when (selectedFilter) {
            LibraryFilter.ALL -> allLoadedBooks
            LibraryFilter.FAVORITES -> allLoadedBooks.filter { it.favorite }
            LibraryFilter.SCANNED -> allLoadedBooks.filter { it.sourceType == "SCANNED" }
            LibraryFilter.OFFLINE -> allLoadedBooks.filter { (offlineCountByBook[it.id] ?: 0) > 0 }
        }
        val filtered = baseBooks.filter { it.matches(searchQuery, selectedCategory) }
        when (selectedSort) {
            LibrarySortOption.RECENT -> filtered
            LibrarySortOption.TITLE -> filtered.sortedBy { BookSearchHelper.normalize(it.title) }
            LibrarySortOption.PROGRESS -> filtered.sortedByDescending { it.progressPercent }
            LibrarySortOption.FAVORITES_FIRST -> filtered.sortedWith(
                compareByDescending<Book> { it.favorite }.thenBy { BookSearchHelper.normalize(it.title) }
            )
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.library_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.library_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val accountCd = stringResource(R.string.library_account_cd, userDisplayName)
                    val contrastCd = if (themeMode == ThemeMode.HIGH_CONTRAST) {
                        stringResource(R.string.library_contrast_disable_cd)
                    } else {
                        stringResource(R.string.library_contrast_enable_cd)
                    }
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            showAccountDialog = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("library_account_button")
                            .semantics {
                                contentDescription = accountCd
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    val isLightTheme = themeMode == ThemeMode.LIGHT
                    val darkModeCd = if (isLightTheme) {
                        stringResource(R.string.library_dark_mode_enable_cd)
                    } else {
                        stringResource(R.string.library_dark_mode_disable_cd)
                    }
                    IconButton(
                        onClick = {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleDarkMode()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("library_dark_mode_toggle")
                            .semantics {
                                contentDescription = darkModeCd
                            }
                    ) {
                        Icon(
                            imageVector = if (isLightTheme) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleHighContrast()
                        },
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("library_contrast_toggle")
                            .semantics {
                                contentDescription = contrastCd
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (themeMode == ThemeMode.HIGH_CONTRAST) {
                                stringResource(R.string.library_contrast_standard)
                            } else {
                                stringResource(R.string.library_contrast_high)
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.library_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("library_search_clear")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.library_search_clear_cd)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("library_search_input")
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(LibraryFilter.entries) { filter ->
                    val selected = selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = {
                            if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedFilter = filter
                        },
                        leadingIcon = if (filter == LibraryFilter.FAVORITES) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        label = {
                            Text(
                                text = stringResource(filter.labelRes),
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("library_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        if (categories.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCategory = null
                            },
                            label = {
                                Text(
                                    text = stringResource(R.string.library_category_all),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("library_category_all")
                        )
                    }
                    items(categories) { category ->
                        val isCatSelected = selectedCategory != null &&
                            BookSearchHelper.normalize(selectedCategory!!) == BookSearchHelper.normalize(category)
                        FilterChip(
                            selected = isCatSelected,
                            onClick = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedCategory = if (isCatSelected) null else category
                            },
                            label = {
                                Text(
                                    text = category,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("library_category_${BookSearchHelper.normalize(category)}")
                        )
                    }
                }
            }
        }

        when (booksState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            is UiState.Error -> {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.library_sync_error_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = booksState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (offlineChapters.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.library_offline_available_note, offlineChapters.size),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val allBooks = booksState.data
                val isSearchOrCategoryActive = searchQuery.isNotBlank() || selectedCategory != null
                val filteredBooks = sortedFilteredBooks

                val resumeBook = allBooks.firstOrNull { it.progressPercent > 0L || it.lastPlayedAt != null }
                    ?: allBooks.firstOrNull()

                if (selectedFilter == LibraryFilter.ALL && !isSearchOrCategoryActive && resumeBook != null) {
                    item {
                        ContinueListeningHeroCard(
                            book = resumeBook,
                            offlineChaptersCount = offlineCountByBook[resumeBook.id] ?: 0,
                            onToggleFavorite = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite(resumeBook)
                            },
                            onPlay = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPlayBook(resumeBook)
                            },
                            onOpen = { onOpenBook(resumeBook) }
                        )
                    }
                }

                if (filteredBooks.isEmpty()) {
                    item {
                        if (isSearchOrCategoryActive) {
                            EmptySearchLibraryCard(
                                onClearFilters = {
                                    searchQuery = ""
                                    selectedCategory = null
                                }
                            )
                        } else {
                            EmptyLibraryCard(
                                filter = selectedFilter,
                                onGoToExplore = onGoToExplore,
                                onGoToScanner = onGoToScanner
                            )
                        }
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = when (selectedFilter) {
                                    LibraryFilter.ALL -> stringResource(R.string.library_count_all, filteredBooks.size)
                                    LibraryFilter.FAVORITES -> stringResource(R.string.library_count_favorites, filteredBooks.size)
                                    LibraryFilter.SCANNED -> stringResource(R.string.library_count_scanned, filteredBooks.size)
                                    LibraryFilter.OFFLINE -> stringResource(R.string.library_count_offline, filteredBooks.size)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { heading() }
                            )
                            Box {
                                OutlinedButton(
                                    onClick = { sortMenuExpanded = true },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("library_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(selectedSort.labelRes),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    LibrarySortOption.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(stringResource(option.labelRes)) },
                                            trailingIcon = if (option == selectedSort) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                                            } else null,
                                            onClick = {
                                                selectedSort = option
                                                sortMenuExpanded = false
                                            },
                                            modifier = Modifier.testTag("library_sort_${option.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(filteredBooks, key = { it.id }) { book ->
                        BookLibraryCard(
                            book = book,
                            offlineCount = offlineCountByBook[book.id] ?: 0,
                            onToggleFavorite = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite(book)
                            },
                            onOpen = { onOpenBook(book) },
                            onPlay = {
                                if (hapticsEnabled) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onPlayBook(book)
                            }
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(80.dp)) }
        }
    }

    if (showAccountDialog) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text(stringResource(R.string.library_account_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = userDisplayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = stringResource(R.string.library_account_dialog_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            showAccountDialog = false
                            onSwitchGoogleAccount()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("library_switch_account_button")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_switch_account_btn))
                    }
                    Button(
                        onClick = {
                            showAccountDialog = false
                            onSignOut()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("library_sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.library_sign_out_btn))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountDialog = false }) {
                    Text(stringResource(R.string.common_close))
                }
            }
        )
    }
}

@Composable
private fun ContinueListeningHeroCard(
    book: Book,
    offlineChaptersCount: Int,
    onToggleFavorite: () -> Unit,
    onPlay: () -> Unit,
    onOpen: () -> Unit
) {
    val openLabel = stringResource(R.string.library_hero_open_cd, book.title)
    val favCd = if (book.favorite) {
        stringResource(R.string.library_favorite_remove_cd, book.title)
    } else {
        stringResource(R.string.library_favorite_add_cd, book.title)
    }
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("continue_listening_card")
            .clickable(
                role = Role.Button,
                onClickLabel = openLabel,
                onClick = onOpen
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BookArtwork(
                coverKey = book.coverKey,
                contentDescription = stringResource(R.string.library_hero_cover_cd, book.title),
                modifier = Modifier.size(width = 82.dp, height = 110.dp),
                cornerRadius = 14.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (book.progressPercent > 0) {
                            stringResource(R.string.library_hero_continue)
                        } else {
                            stringResource(R.string.library_hero_recommended)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hero_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (book.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = favCd,
                            tint = if (book.favorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = book.author,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LinearProgressIndicator(
                    progress = { (book.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.library_hero_progress,
                            book.progressPercent.toInt(),
                            book.chapterCount.toInt()
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    if (offlineChaptersCount > 0) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = stringResource(R.string.library_hero_offline_cd, offlineChaptersCount),
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            FilledIconButton(
                onClick = onPlay,
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("hero_play_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.library_play_cd, book.title),
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun BookLibraryCard(
    book: Book,
    offlineCount: Int,
    onToggleFavorite: () -> Unit,
    onOpen: () -> Unit,
    onPlay: () -> Unit
) {
    val baseDescription = stringResource(
        R.string.library_card_cd,
        book.title,
        book.author,
        book.progressPercent.toInt(),
        book.chapterCount.toInt()
    )
    val offlineSuffix = if (offlineCount > 0) {
        stringResource(R.string.library_card_offline_cd, offlineCount)
    } else {
        ""
    }
    val descriptionText = baseDescription + offlineSuffix
    val openLabel = stringResource(R.string.library_card_open_label, book.title)
    val favCd = if (book.favorite) {
        stringResource(R.string.library_favorite_remove_cd, book.title)
    } else {
        stringResource(R.string.library_favorite_add_cd, book.title)
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("book_card_${book.id}")
            .semantics { contentDescription = descriptionText }
            .clickable(
                role = Role.Button,
                onClickLabel = openLabel,
                onClick = onOpen
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BookArtwork(
                coverKey = book.coverKey,
                contentDescription = null,
                modifier = Modifier.size(width = 64.dp, height = 88.dp),
                cornerRadius = 12.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (book.sourceType == "SCANNED") {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = if (book.sourceType == "SCANNED") {
                                stringResource(R.string.library_badge_ocr)
                            } else {
                                stringResource(R.string.library_badge_free)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (book.category.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = book.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (offlineCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OfflinePin,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = stringResource(R.string.library_badge_offline_short, offlineCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${book.author} · ${formatDurationMinutes(book.totalDurationSeconds)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (book.tags.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        book.tags.take(3).forEach { tag ->
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                LinearProgressIndicator(
                    progress = { (book.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                )
                Text(
                    text = stringResource(
                        R.string.library_hero_progress,
                        book.progressPercent.toInt(),
                        book.chapterCount.toInt()
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("favorite_book_${book.id}")
                ) {
                    Icon(
                        imageVector = if (book.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = favCd,
                        tint = if (book.favorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledIconButton(
                    onClick = onPlay,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("play_book_${book.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.library_play_cd, book.title)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptySearchLibraryCard(onClearFilters: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Text(
                text = stringResource(R.string.library_empty_search_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.library_empty_search_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onClearFilters,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.library_clear_search_btn))
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    filter: LibraryFilter,
    onGoToExplore: () -> Unit,
    onGoToScanner: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = when (filter) {
                    LibraryFilter.SCANNED -> Icons.Rounded.DocumentScanner
                    LibraryFilter.FAVORITES -> Icons.Rounded.FavoriteBorder
                    else -> Icons.Rounded.AutoStories
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            Text(
                text = when (filter) {
                    LibraryFilter.ALL -> stringResource(R.string.library_empty_all_title)
                    LibraryFilter.FAVORITES -> stringResource(R.string.library_empty_favorites_title)
                    LibraryFilter.SCANNED -> stringResource(R.string.library_empty_scanned_title)
                    LibraryFilter.OFFLINE -> stringResource(R.string.library_empty_offline_title)
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when (filter) {
                    LibraryFilter.ALL -> stringResource(R.string.library_empty_all_body)
                    LibraryFilter.FAVORITES -> stringResource(R.string.library_empty_favorites_body)
                    LibraryFilter.SCANNED -> stringResource(R.string.library_empty_scanned_body)
                    LibraryFilter.OFFLINE -> stringResource(R.string.library_empty_offline_body)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = onGoToScanner,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(stringResource(R.string.library_empty_scan_btn))
                }
                OutlinedButton(
                    onClick = onGoToExplore,
                    modifier = Modifier.height(50.dp)
                ) {
                    Text(stringResource(R.string.library_empty_explore_btn))
                }
            }
        }
    }
}
