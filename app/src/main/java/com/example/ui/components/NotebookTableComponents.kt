package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.MasteryStatus
import com.example.data.model.TableColumn
import com.example.data.model.VocabEntry
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticChipColors
import com.example.ui.theme.NewsreaderFontFamily
import kotlinx.coroutines.launch

private val POS_PREFIX_REGEX = Regex("""^\([a-zA-Z.]+\)""")

@Immutable
private data class TableColumnWidths(
    val word: Dp,
    val pronunciation: Dp,
    val wordFamily: Dp,
    val meaning: Dp,
    val synonymsAntonyms: Dp,
    val collocations: Dp,
    val example: Dp
)

@Composable
fun VocabularyNotebookTable(
    entries: List<VocabEntry>,
    hiddenColumns: Set<TableColumn>,
    revealedCells: Set<String>,
    autoFillingIds: Set<String>,
    speakingKey: String?,
    isCompactLandscape: Boolean = false,
    isImeVisible: Boolean = false,
    onOpenWordDetail: (VocabEntry) -> Unit,
    onToggleRevealCell: (String, TableColumn) -> Unit,
    onUpdateEntry: (VocabEntry) -> Unit,
    onAutoFillEntry: (VocabEntry) -> Unit,
    onSpeakWord: (VocabEntry) -> Unit,
    onSpeakExample: (VocabEntry) -> Unit,
    onCycleMastery: (VocabEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val horizontalScrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var editingCell by remember { mutableStateOf<Pair<String, TableColumn>?>(null) }

    val isHorizontallyScrolled by remember {
        derivedStateOf { horizontalScrollState.value > 4 }
    }
    val hasMoreRightScroll by remember {
        derivedStateOf {
            horizontalScrollState.maxValue > 4 &&
                horizontalScrollState.value < horizontalScrollState.maxValue - 4
        }
    }
    val showSnapBackPill by remember {
        derivedStateOf { horizontalScrollState.value > 220 }
    }

    val colWidths = remember(isCompactLandscape) {
        if (isCompactLandscape) {
            TableColumnWidths(
                word = 164.dp,
                pronunciation = 148.dp,
                wordFamily = 176.dp,
                meaning = 232.dp,
                synonymsAntonyms = 212.dp,
                collocations = 196.dp,
                example = 264.dp
            )
        } else {
            TableColumnWidths(
                word = 152.dp,
                pronunciation = 152.dp,
                wordFamily = 180.dp,
                meaning = 236.dp,
                synonymsAntonyms = 218.dp,
                collocations = 200.dp,
                example = 268.dp
            )
        }
    }

    // Cumulative pixel start offsets for scrollable columns 2..7 (for interactive Column Jump Strip)
    val columnJumpOffsetsPx = remember(colWidths, density) {
        with(density) {
            val w2 = colWidths.pronunciation.roundToPx()
            val w3 = colWidths.wordFamily.roundToPx()
            val w4 = colWidths.meaning.roundToPx()
            val w5 = colWidths.synonymsAntonyms.roundToPx()
            val w6 = colWidths.collocations.roundToPx()
            listOf(
                0,
                w2,
                w2 + w3,
                w2 + w3 + w4,
                w2 + w3 + w4 + w5,
                w2 + w3 + w4 + w5 + w6
            )
        }
    }
    val activeColumnIndex by remember(columnJumpOffsetsPx) {
        derivedStateOf {
            val current = horizontalScrollState.value + 40
            val idx = columnJumpOffsetsPx.indexOfLast { current >= it }
            idx.coerceIn(0, columnJumpOffsetsPx.lastIndex)
        }
    }
    val jumpLabels = remember {
        listOf(
            "IPA" to TableColumn.PRONUNCIATION,
            "Family" to TableColumn.WORD_FAMILY,
            "Meaning" to TableColumn.MEANING,
            "Syn / Ant" to TableColumn.SYNONYMS_ANTONYMS,
            "Colloc." to TableColumn.COLLOCATIONS,
            "Example" to TableColumn.EXAMPLE
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isCompactLandscape) 12.dp else 16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Interactive Column Quick-Jump Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f))
                        .horizontalScroll(rememberScrollState())
                        .padding(
                            horizontal = if (isCompactLandscape) 10.dp else 12.dp,
                            vertical = if (isCompactLandscape) 5.dp else 7.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "COLUMNS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                            fontSize = 9.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.padding(end = 2.dp)
                    )
                    jumpLabels.forEachIndexed { idx, (label, column) ->
                        val isActive = activeColumnIndex == idx
                        val isHidden = column in hiddenColumns
                        Surface(
                            onClick = {
                                val target = columnJumpOffsetsPx[idx].coerceAtMost(horizontalScrollState.maxValue)
                                scope.launch {
                                    horizontalScrollState.animateScrollTo(
                                        target,
                                        tween(210, easing = FastOutSlowInEasing)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = BorderStroke(
                                width = 0.7.dp,
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                                }
                            ),
                            modifier = Modifier.testTag("col_jump_${column.key}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                        fontSize = 11.sp
                                    ),
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (isHidden) {
                                    Icon(
                                        imageVector = Icons.Outlined.VisibilityOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.7.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                )
                // Sticky 7-Column Header with Frozen "1. Word" Column + Scrollable Columns 2-7
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TableHeaderCell(
                        title = "1. Word",
                        width = colWidths.word,
                        isHidden = false,
                        compact = isCompactLandscape
                    )
                    FrozenSeamDivider(showShadow = isHorizontallyScrolled)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxHeight()
                                .horizontalScroll(horizontalScrollState),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TableHeaderCell(
                                "2. Pronunciation",
                                colWidths.pronunciation,
                                isHidden = TableColumn.PRONUNCIATION in hiddenColumns,
                                compact = isCompactLandscape
                            )
                            HeaderDivider()
                            TableHeaderCell(
                                "3. Word family",
                                colWidths.wordFamily,
                                isHidden = TableColumn.WORD_FAMILY in hiddenColumns,
                                compact = isCompactLandscape
                            )
                            HeaderDivider()
                            TableHeaderCell(
                                "4. Meaning",
                                colWidths.meaning,
                                isHidden = TableColumn.MEANING in hiddenColumns,
                                compact = isCompactLandscape
                            )
                            HeaderDivider()
                            TableHeaderCell(
                                "5. Synonyms / Antonyms",
                                colWidths.synonymsAntonyms,
                                isHidden = TableColumn.SYNONYMS_ANTONYMS in hiddenColumns,
                                compact = isCompactLandscape
                            )
                            HeaderDivider()
                            TableHeaderCell(
                                "6. Collocations",
                                colWidths.collocations,
                                isHidden = TableColumn.COLLOCATIONS in hiddenColumns,
                                compact = isCompactLandscape
                            )
                            HeaderDivider()
                            TableHeaderCell(
                                "7. Example",
                                colWidths.example,
                                isHidden = TableColumn.EXAMPLE in hiddenColumns,
                                compact = isCompactLandscape
                            )
                        }
                        if (isHorizontallyScrolled) {
                            FrozenScrollEdgeShadow(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .fillMaxHeight()
                            )
                        }
                        if (hasMoreRightScroll) {
                            RightScrollEdgeShadow(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }

                HorizontalDivider(thickness = 1.2.dp, color = MaterialTheme.colorScheme.outline)

                // Body Rows: Frozen Word column on left, synchronized horizontal scroll on right
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(
                        bottom = when {
                            isImeVisible -> 12.dp
                            isCompactLandscape -> 40.dp
                            else -> 72.dp
                        }
                    )
                ) {
                    itemsIndexed(
                        items = entries,
                        key = { _, item -> item.id.ifBlank { item.word } },
                        contentType = { _, _ -> "vocab_table_row" }
                    ) { index, entry ->
                        val rowBg = if (index % 2 == 0) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.48f)
                        }
                        VocabularyFrozenTableRow(
                            entry = entry,
                            rowBg = rowBg,
                            colWidths = colWidths,
                            compact = isCompactLandscape,
                            horizontalScrollState = horizontalScrollState,
                            isHorizontallyScrolled = isHorizontallyScrolled,
                            hasMoreRightScroll = hasMoreRightScroll,
                            hiddenColumns = hiddenColumns,
                            revealedCells = revealedCells,
                            isAutoFilling = entry.id in autoFillingIds,
                            speakingKey = speakingKey,
                            editingColumn = if (editingCell?.first == entry.id) editingCell?.second else null,
                            onOpenWordDetail = { onOpenWordDetail(entry) },
                            onStartEdit = { col -> editingCell = entry.id to col },
                            onFinishEdit = { editingCell = null },
                            onToggleRevealCell = { col -> onToggleRevealCell(entry.id, col) },
                            onUpdateEntry = onUpdateEntry,
                            onAutoFillEntry = { onAutoFillEntry(entry) },
                            onSpeakWord = { onSpeakWord(entry) },
                            onSpeakExample = { onSpeakExample(entry) },
                            onCycleMastery = { onCycleMastery(entry) },
                            onDeleteEntry = { onDeleteEntry(entry.id) }
                        )
                        HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }

            // Floating snap-back pill when scrolled deep into columns 4-7
            AnimatedVisibility(
                visible = showSnapBackPill,
                enter = fadeIn(tween(120, easing = FastOutSlowInEasing)),
                exit = fadeOut(tween(90)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
            ) {
                Surface(
                    onClick = {
                        scope.launch {
                            horizontalScrollState.animateScrollTo(0, tween(200, easing = FastOutSlowInEasing))
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.95f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 3.dp,
                    modifier = Modifier.testTag("scroll_table_start_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_scroll_table_start),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Back to IPA",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(
    title: String,
    width: Dp,
    isHidden: Boolean,
    compact: Boolean
) {
    Row(
        modifier = Modifier
            .width(width)
            .padding(
                horizontal = if (compact) 10.dp else 12.dp,
                vertical = if (compact) 8.dp else 11.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 10.5.sp else 11.5.sp,
                letterSpacing = 0.5.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        if (isHidden) {
            Icon(
                imageVector = Icons.Outlined.VisibilityOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun HeaderDivider() {
    VerticalDivider(
        modifier = Modifier.fillMaxHeight(),
        thickness = 0.8.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun FrozenSeamDivider(showShadow: Boolean) {
    VerticalDivider(
        modifier = Modifier.fillMaxHeight(),
        thickness = if (showShadow) 1.4.dp else 1.dp,
        color = if (showShadow) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun FrozenScrollEdgeShadow(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(12.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        Color.Transparent
                    )
                )
            )
    )
}

@Composable
private fun RightScrollEdgeShadow(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .width(16.dp)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                    )
                )
            )
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VocabularyFrozenTableRow(
    entry: VocabEntry,
    rowBg: Color,
    colWidths: TableColumnWidths,
    compact: Boolean,
    horizontalScrollState: ScrollState,
    isHorizontallyScrolled: Boolean,
    hasMoreRightScroll: Boolean,
    hiddenColumns: Set<TableColumn>,
    revealedCells: Set<String>,
    isAutoFilling: Boolean,
    speakingKey: String?,
    editingColumn: TableColumn?,
    onOpenWordDetail: () -> Unit,
    onStartEdit: (TableColumn) -> Unit,
    onFinishEdit: () -> Unit,
    onToggleRevealCell: (TableColumn) -> Unit,
    onUpdateEntry: (VocabEntry) -> Unit,
    onAutoFillEntry: () -> Unit,
    onSpeakWord: () -> Unit,
    onSpeakExample: () -> Unit,
    onCycleMastery: () -> Unit,
    onDeleteEntry: () -> Unit
) {
    val chips = LocalSemanticChipColors.current
    val isWordSpeaking = speakingKey == "word:${entry.id}"
    val isExampleSpeaking = speakingKey == "example:${entry.id}"
    val cellVertPad = if (compact) 7.dp else 10.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(rowBg),
        verticalAlignment = Alignment.Top
    ) {
        // 1. FROZEN WORD COLUMN (always anchored on the left)
        Column(
            modifier = Modifier
                .width(colWidths.word)
                .fillMaxHeight()
                .background(rowBg)
                .padding(horizontal = if (compact) 10.dp else 10.dp, vertical = cellVertPad),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)
        ) {
            if (editingColumn == TableColumn.WORD) {
                InlineTextEditor(
                    initialValue = entry.word,
                    placeholder = "Word…",
                    singleLine = true,
                    onCommit = { newWord ->
                        if (newWord.trim().isNotEmpty() && newWord.trim() != entry.word) {
                            onUpdateEntry(entry.copy(word = newWord.trim()))
                        }
                        onFinishEdit()
                    }
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenWordDetail)
                        .padding(vertical = 3.dp, horizontal = 2.dp)
                        .testTag("cell_word_${entry.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = entry.word,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = NewsreaderFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 15.5.sp else 16.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_open_word_detail),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            MasteryBadge(
                status = entry.parsedMastery,
                onClick = onCycleMastery,
                modifier = Modifier.testTag("mastery_badge_${entry.id}")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onSpeakWord,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("speak_word_${entry.id}")
                ) {
                    Icon(
                        imageVector = if (isWordSpeaking) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.cd_speak_word),
                        tint = if (isWordSpeaking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(
                    onClick = onAutoFillEntry,
                    enabled = !isAutoFilling,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("autofill_word_${entry.id}")
                ) {
                    if (isAutoFilling) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_autofill_word),
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }

        FrozenSeamDivider(showShadow = isHorizontallyScrolled)

        // 2-7. SYNCHRONIZED SCROLLABLE COLUMNS
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .horizontalScroll(horizontalScrollState),
                verticalAlignment = Alignment.Top
            ) {
                // 2. PRONUNCIATION COLUMN
                HideableTableCell(
                    width = colWidths.pronunciation,
                    verticalPad = cellVertPad,
                    isHidden = TableColumn.PRONUNCIATION in hiddenColumns &&
                        "${entry.id}:${TableColumn.PRONUNCIATION.key}" !in revealedCells,
                    onReveal = { onToggleRevealCell(TableColumn.PRONUNCIATION) }
                ) {
                    if (editingColumn == TableColumn.PRONUNCIATION) {
                        InlineTextEditor(
                            initialValue = entry.pronunciation,
                            placeholder = "/ɪɡˈzɑːm.pəl/",
                            singleLine = true,
                            onCommit = { updated ->
                                if (updated.trim() != entry.pronunciation) {
                                    onUpdateEntry(entry.copy(pronunciation = updated.trim()))
                                }
                                onFinishEdit()
                            }
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onStartEdit(TableColumn.PRONUNCIATION) }
                                .padding(2.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = entry.pronunciation.ifBlank { "Tap to add IPA…" },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                ),
                                color = if (entry.pronunciation.isBlank()) {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                } else {
                                    MaterialTheme.colorScheme.tertiary
                                }
                            )
                            Surface(
                                onClick = onSpeakWord,
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isWordSpeaking) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = stringResource(R.string.cd_speak_word),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (entry.audioUrl.isNotBlank()) "Play audio" else "Voice TTS",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }
                }

                HeaderDivider()

                // 3. WORD FAMILY COLUMN
                HideableTableCell(
                    width = colWidths.wordFamily,
                    verticalPad = cellVertPad,
                    isHidden = TableColumn.WORD_FAMILY in hiddenColumns &&
                        "${entry.id}:${TableColumn.WORD_FAMILY.key}" !in revealedCells,
                    onReveal = { onToggleRevealCell(TableColumn.WORD_FAMILY) }
                ) {
                    if (editingColumn == TableColumn.WORD_FAMILY) {
                        InlineTextEditor(
                            initialValue = entry.wordFamily.joinToString(", "),
                            placeholder = "noun: ..., verb: ..., adj: ...",
                            singleLine = false,
                            onCommit = { raw ->
                                val items = raw.split(",", ";", "\n").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
                                if (items != entry.wordFamily) {
                                    onUpdateEntry(entry.copy(wordFamily = items))
                                }
                                onFinishEdit()
                            }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onStartEdit(TableColumn.WORD_FAMILY) }
                                .padding(2.dp)
                        ) {
                            if (entry.wordFamily.isEmpty()) {
                                EmptyCellHint("Tap to add forms…")
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    entry.wordFamily.forEach { form ->
                                        WordFamilyPill(form, chips.wordFamilyBg, chips.wordFamilyText)
                                    }
                                }
                            }
                        }
                    }
                }

                HeaderDivider()

                // 4. MEANING COLUMN
                HideableTableCell(
                    width = colWidths.meaning,
                    verticalPad = cellVertPad,
                    isHidden = TableColumn.MEANING in hiddenColumns &&
                        "${entry.id}:${TableColumn.MEANING.key}" !in revealedCells,
                    onReveal = { onToggleRevealCell(TableColumn.MEANING) }
                ) {
                    if (editingColumn == TableColumn.MEANING) {
                        InlineTextEditor(
                            initialValue = entry.meaning,
                            placeholder = "(n.) Concise definition…",
                            singleLine = false,
                            onCommit = { raw ->
                                if (raw.trim() != entry.meaning) {
                                    onUpdateEntry(entry.copy(meaning = raw.trim()))
                                }
                                onFinishEdit()
                            }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onStartEdit(TableColumn.MEANING) }
                                .padding(2.dp)
                        ) {
                            if (entry.meaning.isBlank()) {
                                EmptyCellHint("Tap to add meaning…")
                            } else {
                                FormattedMeaningText(meaning = entry.meaning)
                            }
                        }
                    }
                }

                HeaderDivider()

                // 5. SYNONYMS / ANTONYMS COLUMN
                HideableTableCell(
                    width = colWidths.synonymsAntonyms,
                    verticalPad = cellVertPad,
                    isHidden = TableColumn.SYNONYMS_ANTONYMS in hiddenColumns &&
                        "${entry.id}:${TableColumn.SYNONYMS_ANTONYMS.key}" !in revealedCells,
                    onReveal = { onToggleRevealCell(TableColumn.SYNONYMS_ANTONYMS) }
                ) {
                    if (editingColumn == TableColumn.SYNONYMS_ANTONYMS) {
                        val combinedInitial = buildString {
                            append("Syn: ")
                            append(entry.synonyms.joinToString(", "))
                            append("\nAnt: ")
                            append(entry.antonyms.joinToString(", "))
                        }
                        InlineTextEditor(
                            initialValue = combinedInitial,
                            placeholder = "Syn: ...\nAnt: ...",
                            singleLine = false,
                            onCommit = { raw ->
                                val lines = raw.lines()
                                val synLine = lines.firstOrNull { it.trim().startsWith("syn", ignoreCase = true) }
                                    ?: lines.firstOrNull().orEmpty()
                                val antLine = lines.firstOrNull { it.trim().startsWith("ant", ignoreCase = true) }
                                    ?: lines.getOrNull(1).orEmpty()
                                val newSyns = synLine.substringAfter(":", synLine)
                                    .split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
                                val newAnts = antLine.substringAfter(":", antLine)
                                    .split(",", ";").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
                                if (newSyns != entry.synonyms || newAnts != entry.antonyms) {
                                    onUpdateEntry(entry.copy(synonyms = newSyns, antonyms = newAnts))
                                }
                                onFinishEdit()
                            }
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onStartEdit(TableColumn.SYNONYMS_ANTONYMS) }
                                .padding(2.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (entry.synonyms.isEmpty() && entry.antonyms.isEmpty()) {
                                EmptyCellHint("Tap to add syn / ant…")
                            } else {
                                if (entry.synonyms.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        entry.synonyms.forEach { syn ->
                                            SemanticTagChip(
                                                text = syn,
                                                bg = chips.synonymBg,
                                                fg = chips.synonymText,
                                                border = chips.synonymBorder
                                            )
                                        }
                                    }
                                }
                                if (entry.antonyms.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        entry.antonyms.forEach { ant ->
                                            SemanticTagChip(
                                                text = ant,
                                                bg = chips.antonymBg,
                                                fg = chips.antonymText,
                                                border = chips.antonymBorder
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HeaderDivider()

                // 6. COLLOCATIONS COLUMN
                HideableTableCell(
                    width = colWidths.collocations,
                    verticalPad = cellVertPad,
                    isHidden = TableColumn.COLLOCATIONS in hiddenColumns &&
                        "${entry.id}:${TableColumn.COLLOCATIONS.key}" !in revealedCells,
                    onReveal = { onToggleRevealCell(TableColumn.COLLOCATIONS) }
                ) {
                    if (editingColumn == TableColumn.COLLOCATIONS) {
                        InlineTextEditor(
                            initialValue = entry.collocations.joinToString(", "),
                            placeholder = "golden opportunity, seize…",
                            singleLine = false,
                            onCommit = { raw ->
                                val items = raw.split(",", ";", "\n").map { it.trim() }.filter { it.isNotEmpty() }.take(20)
                                if (items != entry.collocations) {
                                    onUpdateEntry(entry.copy(collocations = items))
                                }
                                onFinishEdit()
                            }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onStartEdit(TableColumn.COLLOCATIONS) }
                                .padding(2.dp)
                        ) {
                            if (entry.collocations.isEmpty()) {
                                EmptyCellHint("Tap to add collocations…")
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    entry.collocations.forEach { col ->
                                        SemanticTagChip(
                                            text = col,
                                            bg = chips.collocationBg,
                                            fg = chips.collocationText,
                                            border = chips.collocationBorder
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HeaderDivider()

                // 7. EXAMPLE COLUMN
                HideableTableCell(
                    width = colWidths.example,
                    verticalPad = cellVertPad,
                    isHidden = TableColumn.EXAMPLE in hiddenColumns &&
                        "${entry.id}:${TableColumn.EXAMPLE.key}" !in revealedCells,
                    onReveal = { onToggleRevealCell(TableColumn.EXAMPLE) }
                ) {
                    if (editingColumn == TableColumn.EXAMPLE) {
                        InlineTextEditor(
                            initialValue = entry.example,
                            placeholder = "Write a natural example sentence…",
                            singleLine = false,
                            onCommit = { raw ->
                                if (raw.trim() != entry.example) {
                                    onUpdateEntry(entry.copy(example = raw.trim()))
                                }
                                onFinishEdit()
                            }
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onStartEdit(TableColumn.EXAMPLE) }
                                    .padding(2.dp)
                            ) {
                                if (entry.example.isBlank()) {
                                    EmptyCellHint("Tap to add example…")
                                } else {
                                    Text(
                                        text = rememberHighlightedWord(
                                            sentence = entry.example,
                                            word = entry.word,
                                            accentColor = MaterialTheme.colorScheme.primary
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (entry.example.isNotBlank()) {
                                IconButton(
                                    onClick = onSpeakExample,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("speak_example_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = if (isExampleSpeaking) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = stringResource(R.string.cd_speak_example),
                                        tint = if (isExampleSpeaking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isHorizontallyScrolled) {
                FrozenScrollEdgeShadow(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                )
            }
            if (hasMoreRightScroll) {
                RightScrollEdgeShadow(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun HideableTableCell(
    width: Dp,
    verticalPad: Dp,
    isHidden: Boolean,
    onReveal: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .padding(horizontal = 10.dp, vertical = verticalPad)
    ) {
        if (isHidden) {
            Surface(
                onClick = onReveal,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VisibilityOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Tap to reveal",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            content()
        }
    }
}

@Composable
private fun InlineTextEditor(
    initialValue: String,
    placeholder: String,
    singleLine: Boolean,
    onCommit: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    var hadFocus by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = singleLine,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onCommit(value) }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        hadFocus = true
                    } else if (hadFocus) {
                        onCommit(value)
                    }
                },
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
                inner()
            }
        )
        IconButton(
            onClick = { onCommit(value) },
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Save",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun MasteryBadge(
    status: MasteryStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val chips = LocalSemanticChipColors.current
    val (bg, fg) = when (status) {
        MasteryStatus.NEW -> chips.masteryNewBg to chips.masteryNewText
        MasteryStatus.LEARNING -> chips.masteryLearningBg to chips.masteryLearningText
        MasteryStatus.MASTERED -> chips.masteryMasteredBg to chips.masteryMasteredText
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun WordFamilyPill(form: String, bg: Color, fg: Color) {
    val parsed = remember(form) {
        val idx = form.indexOf(':')
        if (idx >= 0) {
            form.substring(0, idx).trim().lowercase() to form.substring(idx + 1).trim()
        } else {
            "" to form.trim()
        }
    }

    Row(
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (parsed.first.isNotEmpty()) {
            Text(
                text = parsed.first,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                ),
                color = fg.copy(alpha = 0.78f)
            )
        }
        Text(
            text = parsed.second,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            color = fg
        )
    }
}

@Composable
fun SemanticTagChip(
    text: String,
    bg: Color,
    fg: Color,
    border: Color
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
        color = fg,
        modifier = Modifier
            .background(bg, RoundedCornerShape(6.dp))
            .border(0.6.dp, border, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
fun FormattedMeaningText(meaning: String) {
    val parsedLines = remember(meaning) {
        meaning.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val match = POS_PREFIX_REGEX.find(line)
                if (match != null) {
                    val badge = match.value.trim('(', ')')
                    val rest = line.removePrefix(match.value).trim()
                    badge to rest
                } else {
                    null to line
                }
            }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        parsedLines.forEach { (badge, text) ->
            if (badge != null) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier
                            .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun EmptyCellHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    )
}

@Composable
fun rememberHighlightedWord(sentence: String, word: String, accentColor: Color): AnnotatedString =
    remember(sentence, word, accentColor) {
        highlightTargetWord(sentence, word, accentColor)
    }

fun highlightTargetWord(sentence: String, word: String, accentColor: Color): AnnotatedString {
    val cleanWord = word.trim()
    if (cleanWord.isEmpty()) return AnnotatedString(sentence)
    val regex = Regex("(?i)\\b${Regex.escape(cleanWord)}[a-z]*\\b")
    val matches = regex.findAll(sentence).toList()
    if (matches.isEmpty()) return AnnotatedString(sentence)

    return buildAnnotatedString {
        var lastIndex = 0
        matches.forEach { match ->
            if (match.range.first > lastIndex) {
                append(sentence.substring(lastIndex, match.range.first))
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accentColor)) {
                append(match.value)
            }
            lastIndex = match.range.last + 1
        }
        if (lastIndex < sentence.length) {
            append(sentence.substring(lastIndex))
        }
    }
}
