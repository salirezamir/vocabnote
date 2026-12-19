package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.MasteryStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticChipColors
import com.example.ui.theme.NewsreaderFontFamily

@Composable
fun SyncModeStatusPill(
    isOfflineMode: Boolean,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val chips = LocalSemanticChipColors.current
    val bgColor = if (isOfflineMode) chips.masteryLearningBg else chips.masteryMasteredBg
    val fgColor = if (isOfflineMode) chips.masteryLearningText else chips.masteryMasteredText
    val label = stringResource(if (isOfflineMode) R.string.status_pill_local else R.string.status_pill_synced)
    val cdText = stringResource(R.string.cd_sync_status)

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$cdText: $label" }
            .padding(horizontal = 4.dp)
            .testTag("sync_status_pill"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bgColor,
            border = BorderStroke(0.7.dp, fgColor.copy(alpha = 0.28f))
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (compact) 8.dp else 10.dp,
                    vertical = if (compact) 4.dp else 5.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = if (isOfflineMode) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(if (compact) 12.dp else 13.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (compact) 10.5.sp else 11.sp
                    ),
                    color = fgColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun LdoceMicroBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)),
        modifier = modifier.testTag("ldoce_active_badge")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(10.dp)
            )
            Text(
                text = stringResource(R.string.status_pill_ldoce),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.4.sp
                ),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
fun WorkspaceSyncStatusDialog(
    isOfflineMode: Boolean,
    userEmail: String?,
    notebooksCount: Int,
    wordsCount: Int,
    isLongmanActive: Boolean,
    isSigningIn: Boolean,
    onSignInToCloud: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val chips = LocalSemanticChipColors.current
    val accentBg = if (isOfflineMode) chips.masteryLearningBg else chips.masteryMasteredBg
    val accentFg = if (isOfflineMode) chips.masteryLearningText else chips.masteryMasteredText

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accentBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isOfflineMode) Icons.Outlined.CloudOff else Icons.Outlined.CloudDone,
                    contentDescription = null,
                    tint = accentFg,
                    modifier = Modifier.size(22.dp)
                )
            }
        },
        title = {
            Text(
                text = if (isOfflineMode) "Local Offline Storage" else "Google Cloud Sync",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.Bold
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isOfflineMode) {
                        "Your notebooks are stored privately on this device. Sign in with Google anytime to back up and merge all local words into Google Cloud."
                    } else {
                        "Your notebooks stay synced automatically with Google Cloud across your signed-in devices."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusInfoRow(
                            label = "Workspace",
                            value = "$notebooksCount ${if (notebooksCount == 1) "notebook" else "notebooks"} · $wordsCount ${if (wordsCount == 1) "word" else "words"}"
                        )
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        StatusInfoRow(
                            label = "Account",
                            value = if (isOfflineMode) "On-device only" else (userEmail ?: "Signed in")
                        )
                        HorizontalDivider(
                            thickness = 0.6.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                        StatusInfoRow(
                            label = "Dictionary",
                            value = if (isLongmanActive) "Longman Offline SQLite" else "Online Dictionary & AI"
                        )
                    }
                }

                if (isOfflineMode) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Data & Sync Settings", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        },
        confirmButton = {
            if (isOfflineMode) {
                Button(
                    onClick = {
                        onDismiss()
                        onSignInToCloud()
                    },
                    enabled = !isSigningIn,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("sync_dialog_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Sign in & Sync")
                }
            } else {
                Button(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("sync_dialog_settings_button")
                ) {
                    Text("Data & Sync")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun StatusInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun MasteryProgressBar(
    total: Int,
    masteryCounts: Map<MasteryStatus, Int>,
    modifier: Modifier = Modifier
) {
    if (total <= 0) return
    val chips = LocalSemanticChipColors.current
    val mastered = masteryCounts[MasteryStatus.MASTERED] ?: 0
    val learning = masteryCounts[MasteryStatus.LEARNING] ?: 0
    val newCount = masteryCounts[MasteryStatus.NEW] ?: 0
    val masteredPct = ((mastered.toFloat() / total.toFloat()) * 100f).toInt()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("mastery_progress_bar"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$mastered mastered · $learning learning · $newCount new",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$masteredPct%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = if (mastered > 0) chips.masteryMasteredText else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            horizontalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            if (mastered > 0) {
                Box(
                    modifier = Modifier
                        .weight(mastered.toFloat())
                        .fillMaxHeight()
                        .background(chips.masteryMasteredText.copy(alpha = 0.85f))
                )
            }
            if (learning > 0) {
                Box(
                    modifier = Modifier
                        .weight(learning.toFloat())
                        .fillMaxHeight()
                        .background(chips.masteryLearningText.copy(alpha = 0.8f))
                )
            }
            if (newCount > 0) {
                Box(
                    modifier = Modifier
                        .weight(newCount.toFloat())
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                )
            }
        }
    }
}

@Composable
fun LoadingNotebookSkeleton(modifier: Modifier = Modifier) {
    val infiniteTransition = rememberInfiniteTransition(label = "skeleton_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val barColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = pulseAlpha)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("loading_notebook_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(4) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(124.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                        Box(
                            modifier = Modifier
                                .width(62.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(barColor)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.9f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(barColor)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(13.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(barColor)
                    )
                }
            }
        }
    }
}
