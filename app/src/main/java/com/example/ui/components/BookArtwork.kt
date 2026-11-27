package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalDisplayComfort

@Composable
fun BookArtwork(
    coverKey: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val hdEnabled = LocalDisplayComfort.current.hdVisionEnabled
    val filterQuality = if (hdEnabled) FilterQuality.High else FilterQuality.Medium
    val drawableRes = when (coverKey) {
        "classic" -> R.drawable.img_cover_classic
        "nature" -> R.drawable.img_cover_nature
        "poetry" -> R.drawable.img_cover_poetry
        else -> null
    }

    Box(
        modifier = modifier
            .clip(shape)
            .border(
                width = if (hdEnabled) 1.25.dp else 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = shape
            )
    ) {
        if (drawableRes != null) {
            val bitmap = ImageBitmap.imageResource(id = drawableRes)
            Image(
                painter = BitmapPainter(bitmap, filterQuality = filterQuality),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Warm scanned-book emblem
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.secondaryContainer
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DocumentScanner,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(12.dp)
                        .size(34.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f))
                    )
                )
        )
    }
}

@Composable
fun formatDurationMinutes(totalSeconds: Long): String {
    val minutes = (totalSeconds / 60L).coerceAtLeast(1L)
    return if (minutes < 60L) {
        stringResource(R.string.common_minutes_short, minutes.toInt())
    } else {
        val hours = minutes / 60L
        val rem = minutes % 60L
        stringResource(R.string.common_hours_minutes_short, hours.toInt(), rem.toInt())
    }
}
