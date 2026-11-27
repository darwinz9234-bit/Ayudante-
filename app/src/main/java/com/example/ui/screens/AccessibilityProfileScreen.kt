package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hd
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.OfflineChapterEntity
import com.example.data.model.ThemeMode
import com.example.data.model.UserProfile
import com.example.i18n.AppLanguageManager
import com.example.security.PlayUpdateStatus
import com.example.security.SecurityAuditState
import com.example.ui.components.LanguagePickerDialog
import com.example.ui.components.SupportVoluntaryCard
import com.example.ui.theme.DisplayComfortState
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AccessibilityProfileScreen(
    userProfile: UserProfile?,
    userEmail: String?,
    offlineChapters: List<OfflineChapterEntity>,
    securityAuditState: SecurityAuditState,
    displayComfortState: DisplayComfortState = DisplayComfortState(),
    onUpdatePreferences: (
        playbackSpeed: Float?,
        voicePitch: Float?,
        themeMode: ThemeMode?,
        textScale: Float?,
        hapticFeedback: Boolean?,
        spokenFeedback: Boolean?,
        preferredLanguage: String?
    ) -> Unit,
    onToggleHdVision: (Boolean) -> Unit = {},
    onToggleEyeCare: (Boolean) -> Unit = {},
    onWarmthChange: (Float) -> Unit = {},
    onAntiGlareChange: (Float) -> Unit = {},
    onToggleAutoMonthlyUpdate: (Boolean) -> Unit = {},
    onRunSecurityAndUpdateCheck: () -> Unit,
    onInstallDownloadedUpdate: () -> Unit,
    onClearOfflineDownloads: () -> Unit,
    onOpenSupportDialog: () -> Unit = {},
    onOpenAiSupport: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val activeTheme = userProfile?.resolvedThemeMode() ?: ThemeMode.DARK
    val textScale = (userProfile?.textScale ?: 1.0).toFloat()
    val speed = (userProfile?.playbackSpeed ?: 1.0).toFloat()
    val pitch = (userProfile?.voicePitch ?: 1.0).toFloat()
    val hapticsEnabled = userProfile?.hapticFeedback ?: true
    val spokenFeedback = userProfile?.spokenFeedback ?: false
    val language = userProfile?.preferredLanguage ?: AppLanguageManager.currentLanguageCode()

    var isDraggingTextScale by remember { mutableStateOf(false) }
    var textScaleDraft by remember(textScale) { mutableFloatStateOf(textScale) }
    val effectiveTextScale = if (isDraggingTextScale) textScaleDraft else textScale

    var isDraggingWarmth by remember { mutableStateOf(false) }
    var warmthDraft by remember(displayComfortState.warmthLevel) { mutableFloatStateOf(displayComfortState.warmthLevel) }
    val effectiveWarmth = if (isDraggingWarmth) warmthDraft else displayComfortState.warmthLevel

    var isDraggingGlare by remember { mutableStateOf(false) }
    var glareDraft by remember(displayComfortState.antiGlareLevel) { mutableFloatStateOf(displayComfortState.antiGlareLevel) }
    val effectiveGlare = if (isDraggingGlare) glareDraft else displayComfortState.antiGlareLevel

    var isDraggingSpeed by remember { mutableStateOf(false) }
    var speedDraft by remember(speed) { mutableFloatStateOf(speed) }
    val effectiveSpeed = if (isDraggingSpeed) speedDraft else speed

    var isDraggingPitch by remember { mutableStateOf(false) }
    var pitchDraft by remember(pitch) { mutableFloatStateOf(pitch) }
    val effectivePitch = if (isDraggingPitch) pitchDraft else pitch

    var showLanguageDialog by remember { mutableStateOf(false) }

    val totalBytes = offlineChapters.sumOf { it.fileSizeBytes }
    val totalMb = totalBytes / (1024.0 * 1024.0)

    val dateFormatter = remember { DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault()) }
    val lastCheckText = if (securityAuditState.lastCheckEpochMs > 0L) {
        dateFormatter.format(Date(securityAuditState.lastCheckEpochMs))
    } else {
        stringResource(R.string.profile_security_never)
    }
    val nextCheckText = if (securityAuditState.nextCheckEpochMs > 0L) {
        dateFormatter.format(Date(securityAuditState.nextCheckEpochMs))
    } else {
        stringResource(R.string.profile_security_never)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.profile_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.profile_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Visual Accessibility Section
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessibilityNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.profile_visual_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    Text(
                        text = stringResource(R.string.profile_theme_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeOptionChip(
                            label = stringResource(R.string.profile_theme_dark),
                            icon = Icons.Rounded.DarkMode,
                            selected = activeTheme == ThemeMode.DARK,
                            onClick = { onUpdatePreferences(null, null, ThemeMode.DARK, null, null, null, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_dark_chip")
                        )
                        ThemeOptionChip(
                            label = stringResource(R.string.profile_theme_light),
                            icon = Icons.Rounded.LightMode,
                            selected = activeTheme == ThemeMode.LIGHT,
                            onClick = { onUpdatePreferences(null, null, ThemeMode.LIGHT, null, null, null, null) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_light_chip")
                        )
                        ThemeOptionChip(
                            label = stringResource(R.string.profile_theme_hc),
                            icon = Icons.Rounded.Contrast,
                            selected = activeTheme == ThemeMode.HIGH_CONTRAST,
                            onClick = { onUpdatePreferences(null, null, ThemeMode.HIGH_CONTRAST, null, null, null, null) },
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("theme_hc_chip")
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.profile_text_scale_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${(effectiveTextScale * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = effectiveTextScale,
                            onValueChange = { newVal ->
                                isDraggingTextScale = true
                                textScaleDraft = ((newVal * 10f).roundToInt() / 10f).coerceIn(1.0f, 1.8f)
                            },
                            onValueChangeFinished = {
                                isDraggingTextScale = false
                                onUpdatePreferences(null, null, null, textScaleDraft, null, null, null)
                            },
                            valueRange = 1.0f..1.8f,
                            steps = 7,
                            modifier = Modifier.testTag("text_scale_slider")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profile_haptics_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.profile_haptics_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = hapticsEnabled,
                            onCheckedChange = { onUpdatePreferences(null, null, null, null, it, null, null) },
                            modifier = Modifier.testTag("haptics_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profile_spoken_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.profile_spoken_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = spokenFeedback,
                            onCheckedChange = { onUpdatePreferences(null, null, null, null, null, it, null) },
                            modifier = Modifier.testTag("spoken_feedback_switch")
                        )
                    }
                }
            }
        }

        // HD Vision & Eye Comfort Section
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hd_eye_comfort_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hd,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.profile_hd_eyecare_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    Text(
                        text = stringResource(R.string.profile_hd_eyecare_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profile_hd_vision_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.profile_hd_vision_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = displayComfortState.hdVisionEnabled,
                            onCheckedChange = onToggleHdVision,
                            modifier = Modifier.testTag("hd_vision_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RemoveRedEye,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.profile_eyecare_filter_label),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = stringResource(R.string.profile_eyecare_filter_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = displayComfortState.eyeCareFilterEnabled,
                            onCheckedChange = onToggleEyeCare,
                            modifier = Modifier.testTag("eyecare_filter_switch")
                        )
                    }

                    if (displayComfortState.eyeCareFilterEnabled) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_eyecare_warmth_label),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${(effectiveWarmth * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = effectiveWarmth,
                                onValueChange = { newVal ->
                                    isDraggingWarmth = true
                                    warmthDraft = newVal.coerceIn(0f, 1f)
                                    onWarmthChange(warmthDraft)
                                },
                                onValueChangeFinished = {
                                    isDraggingWarmth = false
                                    onWarmthChange(warmthDraft)
                                },
                                valueRange = 0f..1f,
                                modifier = Modifier.testTag("eyecare_warmth_slider")
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.profile_eyecare_antiglare_label),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${(effectiveGlare * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = effectiveGlare,
                                onValueChange = { newVal ->
                                    isDraggingGlare = true
                                    glareDraft = newVal.coerceIn(0f, 1f)
                                    onAntiGlareChange(glareDraft)
                                },
                                onValueChangeFinished = {
                                    isDraggingGlare = false
                                    onAntiGlareChange(glareDraft)
                                },
                                valueRange = 0f..1f,
                                modifier = Modifier.testTag("eyecare_antiglare_slider")
                            )
                        }
                    }
                }
            }
        }

        // Narration Voice & Language Section
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.profile_voice_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.profile_speed_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${"%.2f".format(effectiveSpeed)}x",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = effectiveSpeed,
                            onValueChange = { newVal ->
                                isDraggingSpeed = true
                                speedDraft = ((newVal * 4f).roundToInt() / 4f).coerceIn(0.75f, 2.0f)
                            },
                            onValueChangeFinished = {
                                isDraggingSpeed = false
                                onUpdatePreferences(speedDraft, null, null, null, null, null, null)
                            },
                            valueRange = 0.75f..2.0f,
                            steps = 4
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.profile_pitch_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${"%.1f".format(effectivePitch)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = effectivePitch,
                            onValueChange = { newVal ->
                                isDraggingPitch = true
                                pitchDraft = ((newVal * 10f).roundToInt() / 10f).coerceIn(0.7f, 1.5f)
                            },
                            onValueChangeFinished = {
                                isDraggingPitch = false
                                onUpdatePreferences(null, pitchDraft, null, null, null, null, null)
                            },
                            valueRange = 0.7f..1.5f,
                            steps = 7
                        )
                    }

                    Text(
                        text = stringResource(R.string.language_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedButton(
                        onClick = { showLanguageDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("profile_language_selector_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(
                                R.string.language_current_label,
                                AppLanguageManager.displayNameFor(context, language)
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Monthly Security & Automatic Updates Section
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("security_maintenance_card")
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = stringResource(R.string.profile_security_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() }
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = stringResource(R.string.profile_security_badge),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.profile_security_version_badge, securityAuditState.appVersionName),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.profile_security_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.profile_monthly_auto_update_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.profile_monthly_auto_update_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = securityAuditState.autoMonthlyUpdateEnabled,
                            onCheckedChange = onToggleAutoMonthlyUpdate,
                            modifier = Modifier.testTag("auto_monthly_update_switch")
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (securityAuditState.integrityOk) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (securityAuditState.integrityOk) {
                                    stringResource(R.string.profile_security_status_ok)
                                } else {
                                    stringResource(R.string.profile_security_status_attention)
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (securityAuditState.integrityOk) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                            Text(
                                text = when (securityAuditState.playUpdateStatus) {
                                    PlayUpdateStatus.UP_TO_DATE -> stringResource(R.string.profile_security_play_up_to_date)
                                    PlayUpdateStatus.UPDATE_AVAILABLE -> stringResource(R.string.profile_security_play_available)
                                    PlayUpdateStatus.DOWNLOADED -> stringResource(R.string.profile_security_play_downloaded)
                                    PlayUpdateStatus.PLAY_UNAVAILABLE -> stringResource(R.string.profile_security_play_unavailable)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.profile_security_last_check, lastCheckText),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(R.string.profile_security_next_check, nextCheckText),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = stringResource(
                                    R.string.profile_security_cleaned_stats,
                                    securityAuditState.cleanedTempFiles,
                                    securityAuditState.repairedCacheEntries
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (securityAuditState.playUpdateStatus == PlayUpdateStatus.DOWNLOADED) {
                        Button(
                            onClick = onInstallDownloadedUpdate,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("install_play_update_button")
                        ) {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.profile_security_install_update_btn))
                        }
                    }

                    OutlinedButton(
                        onClick = onRunSecurityAndUpdateCheck,
                        enabled = !securityAuditState.isChecking,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("run_security_update_check_button")
                    ) {
                        if (securityAuditState.isChecking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(R.string.profile_security_checking_btn))
                        } else {
                            Icon(Icons.Rounded.SystemUpdate, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.profile_security_check_now_btn))
                        }
                    }
                }
            }
        }

        // Optional Voluntary Support ($1+ USD)
        item {
            SupportVoluntaryCard(
                hapticsEnabled = hapticsEnabled,
                onOpenSupportDialog = onOpenSupportDialog
            )
        }

        // Offline Storage & Cloud Privacy Section
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Text(
                            text = stringResource(R.string.profile_privacy_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Column {
                                Text(
                                    text = userProfile?.displayName?.ifBlank { stringResource(R.string.profile_google_connected) }
                                        ?: stringResource(R.string.profile_google_connected),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                if (!userEmail.isNullOrBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.profile_cloud_isolated_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(
                            R.string.profile_offline_count,
                            offlineChapters.size,
                            "%.2f".format(totalMb)
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = onOpenAiSupport,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("profile_ai_support_button")
                    ) {
                        Icon(Icons.Rounded.SupportAgent, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.menu_ai_support))
                    }

                    OutlinedButton(
                        onClick = onOpenPrivacyPolicy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("profile_privacy_policy_button")
                    ) {
                        Icon(Icons.Rounded.Policy, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.menu_privacy_policy))
                    }

                    if (offlineChapters.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onClearOfflineDownloads,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("clear_offline_button")
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.profile_clear_offline_btn))
                        }
                    }

                    Button(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.profile_sign_out_btn),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(84.dp)) }
        }
    }

    if (showLanguageDialog) {
        LanguagePickerDialog(
            selectedCode = language,
            onSelectLanguage = { code ->
                AppLanguageManager.applyLanguage(code)
                onUpdatePreferences(null, null, null, null, null, null, code)
            },
            onDismiss = { showLanguageDialog = false }
        )
    }
}

@Composable
private fun ThemeOptionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
        },
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
        },
        modifier = modifier.height(48.dp)
    )
}
