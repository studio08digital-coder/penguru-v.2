package com.example.ui.components

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AssessmentCategory
import com.example.data.ScaleType
import com.example.data.ScoreConverter
import com.example.ui.theme.CategoryUasBgDark
import com.example.ui.theme.CategoryUasBgLight
import com.example.ui.theme.CategoryUasFgDark
import com.example.ui.theme.CategoryUasFgLight
import com.example.ui.theme.MonoScoreMedium
import com.example.ui.theme.MonoScoreSmall
import com.example.ui.theme.ScoreExcellentBg
import com.example.ui.theme.ScoreExcellentBgDark
import com.example.ui.theme.ScoreExcellentFg
import com.example.ui.theme.ScoreExcellentFgDark
import com.example.ui.theme.ScoreFairBg
import com.example.ui.theme.ScoreFairBgDark
import com.example.ui.theme.ScoreFairFg
import com.example.ui.theme.ScoreFairFgDark
import com.example.ui.theme.ScoreGoodBg
import com.example.ui.theme.ScoreGoodBgDark
import com.example.ui.theme.ScoreGoodFg
import com.example.ui.theme.ScoreGoodFgDark
import com.example.ui.theme.ScoreLowBg
import com.example.ui.theme.ScoreLowBgDark
import com.example.ui.theme.ScoreLowFg
import com.example.ui.theme.ScoreLowFgDark
import java.io.BufferedReader
import java.io.InputStreamReader

fun readTextFromUri(context: Context, uri: Uri): Result<String> = runCatching {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.readText()
        }
    } ?: error("File tidak dapat dibaca.")
}

@Composable
fun ThemeModeToggleIconButton(
    isDarkTheme: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "theme_mode_toggle_button"
) {
    val contentDesc = stringResource(
        if (isDarkTheme) R.string.cd_switch_to_light_mode else R.string.cd_switch_to_dark_mode
    )
    IconButton(
        onClick = onToggle,
        modifier = modifier.testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = if (isDarkTheme) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                    contentDescription = contentDesc,
                    tint = if (isDarkTheme) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ScoreBadge(
    score: Double?,
    kkm: Double = 75.0,
    showPredicate: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val (bg, fg) = when {
        score == null -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        score >= 90.0 -> if (isDark) ScoreExcellentBgDark to ScoreExcellentFgDark else ScoreExcellentBg to ScoreExcellentFg
        score >= kkm -> if (isDark) ScoreGoodBgDark to ScoreGoodFgDark else ScoreGoodBg to ScoreGoodFg
        score >= 60.0 -> if (isDark) ScoreFairBgDark to ScoreFairFgDark else ScoreFairBg to ScoreFairFg
        else -> if (isDark) ScoreLowBgDark to ScoreLowFgDark else ScoreLowBg to ScoreLowFg
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = ScoreConverter.formatScore(score),
                style = MonoScoreMedium,
                color = fg
            )
            if (showPredicate && score != null) {
                Text(
                    text = ScoreConverter.predicateForScore(score),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = fg.copy(alpha = 0.9f)
                )
            }
        }
    }
}

@Composable
fun CategoryPill(
    category: AssessmentCategory,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val (bg, fg) = when (category) {
        AssessmentCategory.TUGAS -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        AssessmentCategory.UH -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        AssessmentCategory.UTS -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        AssessmentCategory.UAS -> if (isDark) CategoryUasBgDark to CategoryUasFgDark else CategoryUasBgLight to CategoryUasFgLight
        AssessmentCategory.LAINNYA -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = category.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ScalePill(
    scaleType: ScaleType,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Text(
            text = scaleType.shortLabel,
            style = MonoScoreSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ThreeWayInputStrip(
    manualLabel: String = stringResource(R.string.action_manual),
    pasteLabel: String = stringResource(R.string.action_paste),
    uploadLabel: String = stringResource(R.string.action_upload),
    onManualClick: (() -> Unit)? = null,
    onPasteClick: () -> Unit,
    onUploadClick: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (onManualClick != null) {
            Button(
                onClick = onManualClick,
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("${tagPrefix}_manual_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = manualLabel,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
        FilledTonalButton(
            onClick = onPasteClick,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("${tagPrefix}_paste_button")
        ) {
            Icon(
                imageVector = Icons.Filled.ContentPaste,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = pasteLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
        OutlinedButton(
            onClick = onUploadClick,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("${tagPrefix}_upload_button")
        ) {
            Icon(
                imageVector = Icons.Filled.UploadFile,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = uploadLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1
            )
        }
    }
}

@Composable
fun EmptyStateIllustrationCard(
    title: String,
    subtitle: String,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_roster_1797723195698),
                contentDescription = stringResource(R.string.cd_empty_roster),
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(150.dp)
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (primaryActionLabel != null && onPrimaryAction != null) {
                Button(
                    onClick = onPrimaryAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_state_primary_cta")
                ) {
                    Text(primaryActionLabel)
                }
            }
            if (secondaryActionLabel != null && onSecondaryAction != null) {
                FilledTonalButton(
                    onClick = onSecondaryAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_state_secondary_cta")
                ) {
                    Text(secondaryActionLabel)
                }
            }
        }
    }
}
