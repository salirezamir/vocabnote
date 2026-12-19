package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.TableColumn
import com.example.data.model.VocabEntry
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSemanticChipColors
import com.example.ui.theme.NewsreaderFontFamily

@Composable
fun VocabularyCardList(
    entries: List<VocabEntry>,
    hiddenColumns: Set<TableColumn>,
    autoFillingIds: Set<String>,
    speakingKey: String?,
    isCompactLandscape: Boolean = false,
    isImeVisible: Boolean = false,
    onOpenWordDetail: (VocabEntry) -> Unit,
    onAutoFillEntry: (VocabEntry) -> Unit,
    onSpeakWord: (VocabEntry) -> Unit,
    onCycleMastery: (VocabEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            bottom = when {
                isImeVisible -> 12.dp
                isCompactLandscape -> 36.dp
                else -> 84.dp
            }
        ),
        verticalArrangement = Arrangement.spacedBy(if (isCompactLandscape) 8.dp else 10.dp)
    ) {
        items(
            items = entries,
            key = { it.id.ifBlank { it.word } },
            contentType = { "vocab_summary_card" }
        ) { entry ->
            ScannableVocabSummaryCard(
                entry = entry,
                hiddenColumns = hiddenColumns,
                isAutoFilling = entry.id in autoFillingIds,
                isWordSpeaking = speakingKey == "word:${entry.id}",
                onOpenDetail = { onOpenWordDetail(entry) },
                onAutoFill = { onAutoFillEntry(entry) },
                onSpeakWord = { onSpeakWord(entry) },
                onCycleMastery = { onCycleMastery(entry) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannableVocabSummaryCard(
    entry: VocabEntry,
    hiddenColumns: Set<TableColumn>,
    isAutoFilling: Boolean,
    isWordSpeaking: Boolean,
    onOpenDetail: () -> Unit,
    onAutoFill: () -> Unit,
    onSpeakWord: () -> Unit,
    onCycleMastery: () -> Unit
) {
    val chips = LocalSemanticChipColors.current

    val previewMeaning = remember(entry.meaning) {
        entry.meaning.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("\n")
    }

    val metaSummary = remember(entry) {
        buildList {
            if (entry.wordFamily.isNotEmpty()) add("${entry.wordFamily.size} forms")
            if (entry.synonyms.isNotEmpty()) add("${entry.synonyms.size} syn")
            if (entry.collocations.isNotEmpty()) add("${entry.collocations.size} colloc")
            if (entry.example.isNotBlank()) add("example")
        }.joinToString(" · ")
    }

    Card(
        onClick = onOpenDetail,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vocab_card_${entry.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = entry.word,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = NewsreaderFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        MasteryBadge(status = entry.parsedMastery, onClick = onCycleMastery)
                    }
                    if (entry.pronunciation.isNotBlank() && TableColumn.PRONUNCIATION !in hiddenColumns) {
                        Text(
                            text = entry.pronunciation,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.tertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onSpeakWord,
                    modifier = Modifier.testTag("card_speak_${entry.id}")
                ) {
                    Icon(
                        imageVector = if (isWordSpeaking) Icons.Rounded.GraphicEq else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.cd_speak_word),
                        tint = if (isWordSpeaking) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onAutoFill,
                    enabled = !isAutoFilling,
                    modifier = Modifier.testTag("card_autofill_${entry.id}")
                ) {
                    if (isAutoFilling) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = stringResource(R.string.cd_autofill_word),
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }

            if (previewMeaning.isNotBlank() && TableColumn.MEANING !in hiddenColumns) {
                FormattedMeaningText(meaning = previewMeaning)
            }

            // Up to 2 top collocation or synonym preview pills for quick scanning
            val showCollocations = entry.collocations.isNotEmpty() && TableColumn.COLLOCATIONS !in hiddenColumns
            val showSynonyms = entry.synonyms.isNotEmpty() && TableColumn.SYNONYMS_ANTONYMS !in hiddenColumns
            if (showCollocations || showSynonyms) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (showCollocations) {
                        entry.collocations.take(2).forEach { col ->
                            SemanticTagChip(col, chips.collocationBg, chips.collocationText, chips.collocationBorder)
                        }
                    } else if (showSynonyms) {
                        entry.synonyms.take(3).forEach { syn ->
                            SemanticTagChip(syn, chips.synonymBg, chips.synonymText, chips.synonymBorder)
                        }
                    }
                }
            }

            // Footer metadata + open-sheet cue
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = metaSummary.ifBlank { "Tap to view or fill details" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_open_word_detail),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun CardFieldSection(
    label: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}
