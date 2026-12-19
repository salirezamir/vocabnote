package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.model.AnkiRating
import com.example.data.model.AnkiStudyScheduler
import com.example.data.model.AnkiStudyScheduler.toSrsState
import com.example.data.model.MasteryStatus
import com.example.data.model.SrsState
import com.example.data.model.StudySessionPlan
import com.example.data.model.VocabEntry
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticChipColors
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.viewmodel.NotebookViewMode
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class StudyPromptSide(val label: String) {
    WORD_FIRST("Word → Meaning"),
    MEANING_FIRST("Meaning → Word")
}

private enum class StudyQueueMode {
    SMART_SESSION,
    ALL_WORDS
}

private data class StudyGradeRecord(
    val entryId: String,
    val rating: AnkiRating,
    val previousSrs: SrsState,
    val previousQueue: List<String>,
    val previousIndex: Int,
    val previousClearedIds: Set<String>,
    val previousMissedIds: Set<String>,
    val previousPromotedMasteredIds: Set<String>
)

@Composable
fun FlashcardStudyStudio(
    entries: List<VocabEntry>,
    studySessionSize: Int,
    studyMasteredPercent: Int,
    speakingKey: String?,
    isCompactLandscape: Boolean = false,
    onSpeakWord: (VocabEntry) -> Unit,
    onSpeakExample: (VocabEntry) -> Unit,
    onRecordStudyReview: (VocabEntry, SrsState) -> Unit,
    onOpenStudySettings: () -> Unit,
    onExitToViewMode: (NotebookViewMode) -> Unit,
    modifier: Modifier = Modifier
) {
    if (entries.isEmpty()) return

    val entryMap = remember(entries) { entries.associateBy { it.id } }
    val entryIdsSignature = remember(entries) { entries.map { it.id }.sorted().joinToString("|") }

    var promptSide by rememberSaveable { mutableStateOf(StudyPromptSide.WORD_FIRST) }
    var queueMode by rememberSaveable { mutableStateOf(StudyQueueMode.SMART_SESSION) }
    var sessionRefreshSeed by rememberSaveable { mutableIntStateOf(0) }
    var isShuffled by rememberSaveable { mutableStateOf(false) }

    var sessionPlan by remember {
        mutableStateOf(
            StudySessionPlan(
                entryIds = emptyList(),
                learningCount = 0,
                newCount = 0,
                masteredCount = 0,
                targetSize = studySessionSize,
                isSmartSession = true
            )
        )
    }
    var queueIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf<List<StudyGradeRecord>>(emptyList()) }
    var clearedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var missedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var promotedMasteredIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun rebuildSession(
        mode: StudyQueueMode = queueMode,
        shuffle: Boolean = isShuffled,
        onlyIds: Set<String>? = null
    ) {
        val pool = if (onlyIds != null) {
            entries.filter { it.id in onlyIds }
        } else {
            entries
        }
        val plan = AnkiStudyScheduler.buildSessionDeck(
            entries = pool,
            sessionSize = studySessionSize,
            masteredPercent = studyMasteredPercent,
            isSmartSession = onlyIds == null && mode == StudyQueueMode.SMART_SESSION,
            shuffleWithinTier = shuffle
        )
        sessionPlan = plan
        queueIds = plan.entryIds
        currentIndex = 0
        isFlipped = false
        history = emptyList()
        clearedIds = emptySet()
        missedIds = emptySet()
        promotedMasteredIds = emptySet()
    }

    LaunchedEffect(entryIdsSignature, queueMode, studySessionSize, studyMasteredPercent, sessionRefreshSeed) {
        rebuildSession(mode = queueMode, shuffle = isShuffled)
    }

    val activeEntry = queueIds.getOrNull(currentIndex)?.let { entryMap[it] }
    val nextEntry = queueIds.getOrNull(currentIndex + 1)?.let { entryMap[it] }
    val isSessionComplete = queueIds.isNotEmpty() && currentIndex >= queueIds.size

    val initialUniqueCount = sessionPlan.entryIds.size.coerceAtLeast(1)
    val repeatingRemainingCount = remember(queueIds, currentIndex, missedIds) {
        if (currentIndex >= queueIds.size) 0
        else queueIds.subList(currentIndex, queueIds.size).count { it in missedIds }
    }

    val intervalPreviews = remember(
        activeEntry?.id,
        activeEntry?.masteryStatus,
        activeEntry?.srsIntervalDays,
        activeEntry?.srsEaseFactor,
        activeEntry?.srsRepetitions,
        activeEntry?.srsLapses
    ) {
        activeEntry?.let { AnkiStudyScheduler.previewIntervalLabels(it) } ?: emptyMap()
    }

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 112.dp.toPx() }
    val exitDistancePx = with(density) { 420.dp.toPx() }
    val offsetX = remember { Animatable(0f) }
    var isAnimatingExit by remember { mutableStateOf(false) }

    fun commitGrade(rating: AnkiRating) {
        val entry = activeEntry ?: return
        if (isAnimatingExit) return

        val targetOffset = when (rating) {
            AnkiRating.AGAIN -> -exitDistancePx
            AnkiRating.HARD -> -exitDistancePx * 0.72f
            AnkiRating.GOOD -> exitDistancePx
            AnkiRating.EASY -> exitDistancePx * 1.1f
        }

        scope.launch {
            isAnimatingExit = true
            offsetX.animateTo(
                targetValue = targetOffset,
                animationSpec = tween(durationMillis = 140, easing = FastOutLinearInEasing)
            )

            val prevSrs = entry.toSrsState()
            val nextSrs = AnkiStudyScheduler.evaluateGrade(entry, rating)
            onRecordStudyReview(entry, nextSrs)

            val snapshot = StudyGradeRecord(
                entryId = entry.id,
                rating = rating,
                previousSrs = prevSrs,
                previousQueue = queueIds,
                previousIndex = currentIndex,
                previousClearedIds = clearedIds,
                previousMissedIds = missedIds,
                previousPromotedMasteredIds = promotedMasteredIds
            )

            val updatedQueue = if (rating == AnkiRating.AGAIN) {
                AnkiStudyScheduler.requeueAgainCard(
                    queue = queueIds,
                    currentIndex = currentIndex,
                    entryId = entry.id,
                    spacing = 3
                )
            } else {
                queueIds
            }

            if (rating == AnkiRating.AGAIN) {
                missedIds = missedIds + entry.id
                clearedIds = clearedIds - entry.id
            } else {
                clearedIds = clearedIds + entry.id
                if (nextSrs.masteryStatus == MasteryStatus.MASTERED &&
                    prevSrs.masteryStatus != MasteryStatus.MASTERED
                ) {
                    promotedMasteredIds = promotedMasteredIds + entry.id
                }
            }

            history = history + snapshot
            queueIds = updatedQueue
            currentIndex += 1
            isFlipped = false
            offsetX.snapTo(0f)
            isAnimatingExit = false
        }
    }

    fun undoLastGrade() {
        val last = history.lastOrNull() ?: return
        if (isAnimatingExit) return
        val targetEntry = entryMap[last.entryId]
        if (targetEntry != null) {
            onRecordStudyReview(targetEntry, last.previousSrs)
        }
        queueIds = last.previousQueue
        currentIndex = last.previousIndex.coerceIn(0, (last.previousQueue.size - 1).coerceAtLeast(0))
        clearedIds = last.previousClearedIds
        missedIds = last.previousMissedIds
        promotedMasteredIds = last.previousPromotedMasteredIds
        history = history.dropLast(1)
        isFlipped = false
        scope.launch { offsetX.snapTo(0f) }
    }

    val progressFraction = (clearedIds.size.toFloat() / initialUniqueCount.toFloat()).coerceIn(0f, 1f)

    if (isSessionComplete) {
        val remainingDueCount = remember(entries) {
            AnkiStudyScheduler.countDueEntries(entries)
        }
        StudySessionSummaryCard(
            uniqueWordsCompleted = clearedIds.size.coerceAtLeast(sessionPlan.entryIds.size),
            totalReviews = history.size,
            newlyMasteredCount = promotedMasteredIds.size,
            missedEntriesCount = missedIds.size,
            remainingDueCount = remainingDueCount,
            nextSessionSize = studySessionSize.coerceAtMost(entries.size),
            isCompactLandscape = isCompactLandscape,
            onStartNextSession = {
                sessionRefreshSeed += 1
            },
            onPracticeMissed = {
                rebuildSession(mode = StudyQueueMode.ALL_WORDS, shuffle = false, onlyIds = missedIds)
            },
            onBackToNotebook = { onExitToViewMode(NotebookViewMode.TABLE) },
            modifier = modifier
        )
        return
    }

    if (activeEntry == null) return

    val isCurrentCardRetry = activeEntry.id in missedIds

    if (isCompactLandscape) {
        Row(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1.32f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Swipeable3DFlashcardDeck(
                    entry = activeEntry,
                    nextEntry = nextEntry,
                    promptSide = promptSide,
                    isFlipped = isFlipped,
                    isRetryCard = isCurrentCardRetry,
                    speakingKey = speakingKey,
                    offsetX = offsetX,
                    swipeThresholdPx = swipeThresholdPx,
                    isAnimatingExit = isAnimatingExit,
                    isCompactLandscape = true,
                    onToggleFlip = { if (!isAnimatingExit) isFlipped = !isFlipped },
                    onSwipeCommit = { commitGrade(it) },
                    onSpeakWord = { onSpeakWord(activeEntry) },
                    onSpeakExample = { onSpeakExample(activeEntry) },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                modifier = Modifier
                    .weight(0.96f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                StudyControlsCompactColumn(
                    clearedCount = clearedIds.size,
                    totalUniqueWords = initialUniqueCount,
                    repeatingCount = repeatingRemainingCount,
                    progressFraction = progressFraction,
                    sessionPlan = sessionPlan,
                    totalAvailableEntries = entries.size,
                    studySessionSize = studySessionSize,
                    studyMasteredPercent = studyMasteredPercent,
                    promptSide = promptSide,
                    queueMode = queueMode,
                    isShuffled = isShuffled,
                    onExitToTable = { onExitToViewMode(NotebookViewMode.TABLE) },
                    onTogglePromptSide = {
                        promptSide = if (promptSide == StudyPromptSide.WORD_FIRST) {
                            StudyPromptSide.MEANING_FIRST
                        } else {
                            StudyPromptSide.WORD_FIRST
                        }
                        isFlipped = false
                    },
                    onToggleQueueMode = {
                        queueMode = if (queueMode == StudyQueueMode.SMART_SESSION) {
                            StudyQueueMode.ALL_WORDS
                        } else {
                            StudyQueueMode.SMART_SESSION
                        }
                    },
                    onShuffle = {
                        isShuffled = true
                        sessionRefreshSeed += 1
                    },
                    onOpenStudySettings = onOpenStudySettings
                )

                Spacer(modifier = Modifier.height(8.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { if (!isAnimatingExit) isFlipped = !isFlipped },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("study_flip_button")
                    ) {
                        Icon(Icons.Outlined.Flip, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isFlipped) "Show Prompt" else "Flip Card")
                    }

                    StudyGradeActionBar(
                        canUndo = history.isNotEmpty() && !isAnimatingExit,
                        intervalPreviews = intervalPreviews,
                        isCompact = true,
                        onUndo = { undoLastGrade() },
                        onGrade = { commitGrade(it) }
                    )
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StudyHeaderBar(
                clearedCount = clearedIds.size,
                totalUniqueWords = initialUniqueCount,
                repeatingCount = repeatingRemainingCount,
                progressFraction = progressFraction,
                sessionPlan = sessionPlan,
                totalAvailableEntries = entries.size,
                studySessionSize = studySessionSize,
                studyMasteredPercent = studyMasteredPercent,
                promptSide = promptSide,
                queueMode = queueMode,
                isShuffled = isShuffled,
                onExitToTable = { onExitToViewMode(NotebookViewMode.TABLE) },
                onTogglePromptSide = {
                    promptSide = if (promptSide == StudyPromptSide.WORD_FIRST) {
                        StudyPromptSide.MEANING_FIRST
                    } else {
                        StudyPromptSide.WORD_FIRST
                    }
                    isFlipped = false
                },
                onToggleQueueMode = {
                    queueMode = if (queueMode == StudyQueueMode.SMART_SESSION) {
                        StudyQueueMode.ALL_WORDS
                    } else {
                        StudyQueueMode.SMART_SESSION
                    }
                },
                onShuffle = {
                    isShuffled = true
                    sessionRefreshSeed += 1
                },
                onOpenStudySettings = onOpenStudySettings
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Swipeable3DFlashcardDeck(
                    entry = activeEntry,
                    nextEntry = nextEntry,
                    promptSide = promptSide,
                    isFlipped = isFlipped,
                    isRetryCard = isCurrentCardRetry,
                    speakingKey = speakingKey,
                    offsetX = offsetX,
                    swipeThresholdPx = swipeThresholdPx,
                    isAnimatingExit = isAnimatingExit,
                    isCompactLandscape = false,
                    onToggleFlip = { if (!isAnimatingExit) isFlipped = !isFlipped },
                    onSwipeCommit = { commitGrade(it) },
                    onSpeakWord = { onSpeakWord(activeEntry) },
                    onSpeakExample = { onSpeakExample(activeEntry) },
                    modifier = Modifier.fillMaxSize()
                )
            }

            StudyGradeActionBar(
                canUndo = history.isNotEmpty() && !isAnimatingExit,
                intervalPreviews = intervalPreviews,
                isCompact = false,
                onUndo = { undoLastGrade() },
                onGrade = { commitGrade(it) }
            )
        }
    }
}

@Composable
private fun StudyHeaderBar(
    clearedCount: Int,
    totalUniqueWords: Int,
    repeatingCount: Int,
    progressFraction: Float,
    sessionPlan: StudySessionPlan,
    totalAvailableEntries: Int,
    studySessionSize: Int,
    studyMasteredPercent: Int,
    promptSide: StudyPromptSide,
    queueMode: StudyQueueMode,
    isShuffled: Boolean,
    onExitToTable: () -> Unit,
    onTogglePromptSide: () -> Unit,
    onToggleQueueMode: () -> Unit,
    onShuffle: () -> Unit,
    onOpenStudySettings: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "study_progress"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                onClick = onExitToTable,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("study_exit_to_table")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_exit_study),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Icon(
                        imageVector = Icons.Outlined.TableChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Table",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (repeatingCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                    ) {
                        Text(
                            text = "$repeatingCount retry",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "$clearedCount / $totalUniqueWords",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("study_progress_counter")
                )
            }
        }

        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeCap = StrokeCap.Round
        )

        SessionMixStrip(sessionPlan = sessionPlan)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudyControlPill(
                icon = Icons.Outlined.School,
                label = if (queueMode == StudyQueueMode.SMART_SESSION) {
                    "Smart ($studySessionSize)"
                } else {
                    "All ($totalAvailableEntries)"
                },
                highlighted = queueMode == StudyQueueMode.SMART_SESSION,
                onClick = onToggleQueueMode,
                testTag = "study_queue_mode_toggle"
            )
            StudyControlPill(
                icon = Icons.Outlined.SwapHoriz,
                label = promptSide.label,
                highlighted = promptSide == StudyPromptSide.MEANING_FIRST,
                onClick = onTogglePromptSide,
                testTag = "study_prompt_side_toggle"
            )
            StudyControlPill(
                icon = Icons.Outlined.Shuffle,
                label = if (isShuffled) "Shuffled" else "Shuffle",
                highlighted = isShuffled,
                onClick = onShuffle,
                testTag = "study_shuffle_button"
            )
            StudyControlPill(
                icon = Icons.Outlined.Tune,
                label = "${studyMasteredPercent}% Mastered",
                highlighted = false,
                onClick = onOpenStudySettings,
                testTag = "study_settings_button"
            )
        }
    }
}

@Composable
private fun StudyControlsCompactColumn(
    clearedCount: Int,
    totalUniqueWords: Int,
    repeatingCount: Int,
    progressFraction: Float,
    sessionPlan: StudySessionPlan,
    totalAvailableEntries: Int,
    studySessionSize: Int,
    studyMasteredPercent: Int,
    promptSide: StudyPromptSide,
    queueMode: StudyQueueMode,
    isShuffled: Boolean,
    onExitToTable: () -> Unit,
    onTogglePromptSide: () -> Unit,
    onToggleQueueMode: () -> Unit,
    onShuffle: () -> Unit,
    onOpenStudySettings: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
        label = "study_progress_land"
    )

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                onClick = onExitToTable,
                shape = RoundedCornerShape(9.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.testTag("study_exit_to_table")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_exit_study),
                        modifier = Modifier.size(14.dp)
                    )
                    Text("Table", style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (repeatingCount > 0) {
                    Text(
                        text = "$repeatingCount retry",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = "$clearedCount / $totalUniqueWords",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("study_progress_counter")
                )
            }
        }

        LinearProgressIndicator(
            progress = { animatedProgress },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            strokeCap = StrokeCap.Round
        )

        SessionMixStrip(sessionPlan = sessionPlan)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudyControlPill(
                icon = Icons.Outlined.School,
                label = if (queueMode == StudyQueueMode.SMART_SESSION) "Smart ($studySessionSize)" else "All ($totalAvailableEntries)",
                highlighted = queueMode == StudyQueueMode.SMART_SESSION,
                onClick = onToggleQueueMode,
                testTag = "study_queue_mode_toggle",
                modifier = Modifier.weight(1f)
            )
            StudyControlPill(
                icon = Icons.Outlined.Tune,
                label = "${studyMasteredPercent}%",
                highlighted = false,
                onClick = onOpenStudySettings,
                testTag = "study_settings_button"
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StudyControlPill(
                icon = Icons.Outlined.SwapHoriz,
                label = if (promptSide == StudyPromptSide.WORD_FIRST) "Word" else "Meaning",
                highlighted = promptSide == StudyPromptSide.MEANING_FIRST,
                onClick = onTogglePromptSide,
                testTag = "study_prompt_side_toggle",
                modifier = Modifier.weight(1f)
            )
            StudyControlPill(
                icon = Icons.Outlined.Shuffle,
                label = "Shuffle",
                highlighted = isShuffled,
                onClick = onShuffle,
                testTag = "study_shuffle_button",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SessionMixStrip(sessionPlan: StudySessionPlan) {
    val segments = buildList {
        if (sessionPlan.learningCount > 0) add(Triple("${sessionPlan.learningCount} Learning", MaterialTheme.colorScheme.secondary, true))
        if (sessionPlan.newCount > 0) add(Triple("${sessionPlan.newCount} New", MaterialTheme.colorScheme.tertiary, true))
        if (sessionPlan.masteredCount > 0) add(Triple("${sessionPlan.masteredCount} Mastered", MaterialTheme.colorScheme.primary, true))
    }
    if (segments.isEmpty()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .testTag("study_session_mix_strip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        segments.forEach { (label, dotColor, _) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun StudyControlPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            0.9.dp,
            if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Swipeable3DFlashcardDeck(
    entry: VocabEntry,
    nextEntry: VocabEntry?,
    promptSide: StudyPromptSide,
    isFlipped: Boolean,
    isRetryCard: Boolean,
    speakingKey: String?,
    offsetX: Animatable<Float, *>,
    swipeThresholdPx: Float,
    isAnimatingExit: Boolean,
    isCompactLandscape: Boolean,
    onToggleFlip: () -> Unit,
    onSwipeCommit: (AnkiRating) -> Unit,
    onSpeakWord: () -> Unit,
    onSpeakExample: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val maxPeekShiftPx = remember(density) { with(density) { 12.dp.toPx() } }
    val cameraDist = remember(density) { 14f * density.density }

    val flipRotation = remember(entry.id) { Animatable(if (isFlipped) 180f else 0f) }
    LaunchedEffect(entry.id, isFlipped) {
        val target = if (isFlipped) 180f else 0f
        if (flipRotation.value != target) {
            flipRotation.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 520f)
            )
        }
    }

    Box(
        modifier = modifier.padding(vertical = if (isCompactLandscape) 2.dp else 4.dp),
        contentAlignment = Alignment.Center
    ) {
        if (nextEntry != null) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = (abs(offsetX.value) / swipeThresholdPx).coerceIn(0f, 1f)
                        val scale = 0.94f + (0.06f * p)
                        scaleX = scale
                        scaleY = scale
                        translationY = maxPeekShiftPx * (1f - p)
                        alpha = 0.72f + (0.28f * p)
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (promptSide == StudyPromptSide.WORD_FIRST) {
                            nextEntry.word
                        } else {
                            nextEntry.meaning.ifBlank { nextEntry.word }
                        },
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = NewsreaderFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val x = offsetX.value
                    translationX = x
                    rotationZ = (x / swipeThresholdPx).coerceIn(-1.4f, 1.4f) * 8.5f
                    rotationY = flipRotation.value
                    cameraDistance = cameraDist
                }
                .pointerInput(entry.id, isAnimatingExit) {
                    if (isAnimatingExit) return@pointerInput
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                offsetX.snapTo(offsetX.value + dragAmount)
                            }
                        },
                        onDragEnd = {
                            when {
                                offsetX.value >= swipeThresholdPx -> onSwipeCommit(AnkiRating.GOOD)
                                offsetX.value <= -swipeThresholdPx -> onSwipeCommit(AnkiRating.AGAIN)
                                else -> scope.launch {
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 580f)
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 580f)
                                )
                            }
                        }
                    )
                }
                .clickable(enabled = !isAnimatingExit) { onToggleFlip() }
                .testTag("flashcard_surface")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                FlashcardFrontFace(
                    entry = entry,
                    promptSide = promptSide,
                    isRetryCard = isRetryCard,
                    isWordSpeaking = speakingKey == "word:${entry.id}",
                    isCompactLandscape = isCompactLandscape,
                    onSpeakWord = onSpeakWord,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (isFlipped) 0f else 1f)
                        .graphicsLayer {
                            alpha = if (flipRotation.value <= 90f) 1f else 0f
                        }
                )

                FlashcardBackFace(
                    entry = entry,
                    promptSide = promptSide,
                    isWordSpeaking = speakingKey == "word:${entry.id}",
                    isExampleSpeaking = speakingKey == "example:${entry.id}",
                    isCompactLandscape = isCompactLandscape,
                    onSpeakWord = onSpeakWord,
                    onSpeakExample = onSpeakExample,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (isFlipped) 1f else 0f)
                        .graphicsLayer {
                            rotationY = 180f
                            alpha = if (flipRotation.value > 90f) 1f else 0f
                        }
                )

                // GPU-only Swipe Stamp Overlays
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                        .graphicsLayer {
                            if (flipRotation.value > 90f) rotationY = 180f
                        }
                        .padding(18.dp)
                ) {
                    // Right swipe -> GOOD stamp
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                        border = BorderStroke(1.4.dp, MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .graphicsLayer {
                                val x = offsetX.value
                                alpha = if (x > 20f) {
                                    ((x - 20f) / (swipeThresholdPx - 20f)).coerceIn(0.25f, 1f)
                                } else {
                                    0f
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "GOOD",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    // Left swipe -> AGAIN stamp
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f),
                        border = BorderStroke(1.4.dp, MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .graphicsLayer {
                                val x = offsetX.value
                                alpha = if (x < -20f) {
                                    (((-x) - 20f) / (swipeThresholdPx - 20f)).coerceIn(0.25f, 1f)
                                } else {
                                    0f
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Replay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "AGAIN · REPEAT",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlashcardFrontFace(
    entry: VocabEntry,
    promptSide: StudyPromptSide,
    isRetryCard: Boolean,
    isWordSpeaking: Boolean,
    isCompactLandscape: Boolean,
    onSpeakWord: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = if (isCompactLandscape) 20.dp else 24.dp,
                vertical = if (isCompactLandscape) 14.dp else 20.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (promptSide == StudyPromptSide.WORD_FIRST) "PROMPT · WORD" else "PROMPT · MEANING",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isRetryCard) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
                    ) {
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                MasteryBadge(status = entry.parsedMastery, onClick = {})
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (isCompactLandscape) 10.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (promptSide == StudyPromptSide.WORD_FIRST) {
                Text(
                    text = entry.word,
                    style = (if (isCompactLandscape) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displaySmall)
                        .copy(fontFamily = NewsreaderFontFamily, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                if (entry.pronunciation.isNotBlank()) {
                    Text(
                        text = entry.pronunciation,
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.tertiary,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = onSpeakWord,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("study_front_speak_button")
                ) {
                    Icon(
                        imageVector = if (isWordSpeaking) Icons.Rounded.GraphicEq else Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.cd_speak_word),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Listen")
                }
            } else {
                if (entry.meaning.isNotBlank()) {
                    Text(
                        text = entry.meaning,
                        style = (if (isCompactLandscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                            .copy(fontFamily = NewsreaderFontFamily, lineHeight = 28.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        text = "No meaning recorded yet — tap to see word",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if (entry.example.isNotBlank()) {
                    val maskedExample = remember(entry.example, entry.word) {
                        maskTargetWordInExample(entry.example, entry.word)
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = maskedExample,
                            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Flip,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Tap to flip · Swipe left for Again, right for Good",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlashcardBackFace(
    entry: VocabEntry,
    promptSide: StudyPromptSide,
    isWordSpeaking: Boolean,
    isExampleSpeaking: Boolean,
    isCompactLandscape: Boolean,
    onSpeakWord: () -> Unit,
    onSpeakExample: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chips = LocalSemanticChipColors.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = if (isCompactLandscape) 18.dp else 22.dp,
                vertical = if (isCompactLandscape) 14.dp else 18.dp
            ),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (promptSide == StudyPromptSide.MEANING_FIRST) "ANSWER · WORD" else "ANSWER · DETAILS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = entry.word,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = NewsreaderFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (entry.pronunciation.isNotBlank()) {
                    Text(
                        text = entry.pronunciation,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                if (entry.srsRepetitions > 0 || entry.srsLapses > 0) {
                    val intervalText = AnkiStudyScheduler.formatIntervalDays(entry.srsIntervalDays)
                    val easeText = String.format(Locale.US, "%.2f", entry.srsEaseFactor)
                    Text(
                        text = "SRS: $intervalText · Ease $easeText · Reps ${entry.srsRepetitions}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }

            IconButton(
                onClick = onSpeakWord,
                modifier = Modifier.testTag("study_back_speak_word")
            ) {
                Icon(
                    imageVector = if (isWordSpeaking) Icons.Rounded.GraphicEq else Icons.Rounded.VolumeUp,
                    contentDescription = stringResource(R.string.cd_speak_word),
                    tint = if (isWordSpeaking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (entry.meaning.isNotBlank()) {
            CardFieldSection("MEANING") {
                FormattedMeaningText(meaning = entry.meaning)
            }
        }

        if (entry.wordFamily.isNotEmpty()) {
            CardFieldSection("WORD FAMILY") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    entry.wordFamily.forEach { WordFamilyPill(it, chips.wordFamilyBg, chips.wordFamilyText) }
                }
            }
        }

        if (entry.synonyms.isNotEmpty() || entry.antonyms.isNotEmpty()) {
            CardFieldSection("SYNONYMS & ANTONYMS") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    entry.synonyms.forEach {
                        SemanticTagChip(it, chips.synonymBg, chips.synonymText, chips.synonymBorder)
                    }
                    entry.antonyms.forEach {
                        SemanticTagChip(it, chips.antonymBg, chips.antonymText, chips.antonymBorder)
                    }
                }
            }
        }

        if (entry.collocations.isNotEmpty()) {
            CardFieldSection("COLLOCATIONS") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    entry.collocations.forEach {
                        SemanticTagChip(it, chips.collocationBg, chips.collocationText, chips.collocationBorder)
                    }
                }
            }
        }

        if (entry.example.isNotBlank()) {
            CardFieldSection("EXAMPLE") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = rememberHighlightedWord(
                                sentence = entry.example,
                                word = entry.word,
                                accentColor = MaterialTheme.colorScheme.primary
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onSpeakExample) {
                            Icon(
                                imageVector = if (isExampleSpeaking) Icons.Rounded.GraphicEq else Icons.Rounded.VolumeUp,
                                contentDescription = stringResource(R.string.cd_speak_example),
                                tint = if (isExampleSpeaking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudyGradeActionBar(
    canUndo: Boolean,
    intervalPreviews: Map<AnkiRating, String>,
    isCompact: Boolean,
    onUndo: () -> Unit,
    onGrade: (AnkiRating) -> Unit
) {
    val buttonHeight = if (isCompact) 48.dp else 54.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isCompact) 5.dp else 7.dp)
    ) {
        Surface(
            onClick = onUndo,
            enabled = canUndo,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(width = 48.dp, height = buttonHeight)
                .testTag("study_undo_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.cd_undo_grade),
                    tint = if (canUndo) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    },
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        AnkiRatingButton(
            rating = AnkiRating.AGAIN,
            intervalLabel = intervalPreviews[AnkiRating.AGAIN] ?: "Repeat",
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f),
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
            height = buttonHeight,
            onClick = { onGrade(AnkiRating.AGAIN) },
            testTag = "study_grade_again",
            modifier = Modifier.weight(1f)
        )

        AnkiRatingButton(
            rating = AnkiRating.HARD,
            intervalLabel = intervalPreviews[AnkiRating.HARD] ?: "12h",
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
            height = buttonHeight,
            onClick = { onGrade(AnkiRating.HARD) },
            testTag = "study_grade_hard",
            modifier = Modifier.weight(1f)
        )

        AnkiRatingButton(
            rating = AnkiRating.GOOD,
            intervalLabel = intervalPreviews[AnkiRating.GOOD] ?: "1d",
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            borderColor = null,
            height = buttonHeight,
            onClick = { onGrade(AnkiRating.GOOD) },
            testTag = "study_grade_good",
            modifier = Modifier.weight(1f)
        )

        AnkiRatingButton(
            rating = AnkiRating.EASY,
            intervalLabel = intervalPreviews[AnkiRating.EASY] ?: "4d",
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f),
            height = buttonHeight,
            onClick = { onGrade(AnkiRating.EASY) },
            testTag = "study_grade_easy",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AnkiRatingButton(
    rating: AnkiRating,
    intervalLabel: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color?,
    height: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = borderColor?.let { BorderStroke(1.dp, it) },
        modifier = modifier
            .height(height)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = rating.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = intervalLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                ),
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudySessionSummaryCard(
    uniqueWordsCompleted: Int,
    totalReviews: Int,
    newlyMasteredCount: Int,
    missedEntriesCount: Int,
    remainingDueCount: Int,
    nextSessionSize: Int,
    isCompactLandscape: Boolean,
    onStartNextSession: () -> Unit,
    onPracticeMissed: () -> Unit,
    onBackToNotebook: () -> Unit,
    modifier: Modifier = Modifier
) {
    val firstTryPassed = (uniqueWordsCompleted - missedEntriesCount).coerceAtLeast(0)
    val accuracyPct = if (uniqueWordsCompleted == 0) {
        100
    } else {
        ((firstTryPassed * 100f) / uniqueWordsCompleted).roundToInt().coerceIn(0, 100)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = if (isCompactLandscape) 620.dp else 480.dp)
                .padding(vertical = 8.dp)
                .testTag("study_summary_card")
        ) {
            Column(
                modifier = Modifier.padding(if (isCompactLandscape) 18.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Session Complete",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontFamily = NewsreaderFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = buildString {
                            append("Completed $uniqueWordsCompleted word${if (uniqueWordsCompleted == 1) "" else "s"} across $totalReviews review${if (totalReviews == 1) "" else "s"}.")
                            if (remainingDueCount > 0) {
                                append(" $remainingDueCount word${if (remainingDueCount == 1) "" else "s"} still due.")
                            } else {
                                append(" All scheduled reviews are caught up!")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatTile(
                        value = "$totalReviews",
                        label = "Reviews",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        value = "$accuracyPct%",
                        label = "First Try",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SummaryStatTile(
                        value = "+$newlyMasteredCount",
                        label = "Mastered",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.weight(1f)
                    )
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onStartNextSession,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("study_next_session_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start Next Session ($nextSessionSize)")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (missedEntriesCount > 0) {
                            FilledTonalButton(
                                onClick = onPracticeMissed,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("study_practice_missed_button")
                            ) {
                                Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Missed ($missedEntriesCount)", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = onBackToNotebook,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("study_back_to_table_button")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Notebook", maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatTile(
    value: String,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = tint
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun maskTargetWordInExample(example: String, targetWord: String): String {
    val cleanTarget = targetWord.trim()
    if (cleanTarget.isBlank()) return example
    val escaped = Regex.escape(cleanTarget)
    val stem = if (cleanTarget.length >= 5) {
        Regex.escape(cleanTarget.dropLast(1))
    } else {
        escaped
    }
    val pattern = Regex("(?i)\\b(?:$escaped|$stem[a-z]{0,4})\\b")
    return pattern.replace(example, "______")
}
