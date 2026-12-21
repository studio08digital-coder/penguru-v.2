package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CategoryWeights
import com.example.data.ImportExportParsers
import com.example.data.ScoreConverter
import com.example.data.StudentRecap
import com.example.ui.GradebookSnapshot
import com.example.ui.components.ClassFilterDropdown
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.FilterDropdown
import com.example.ui.components.ScoreBadge
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.MonoScoreMedium
import com.example.ui.theme.MonoScoreSmall
import com.example.ui.theme.ScoreExcellentBg
import com.example.ui.theme.ScoreExcellentBgDark
import com.example.ui.theme.ScoreExcellentFg
import com.example.ui.theme.ScoreExcellentFgDark
import com.example.ui.theme.ScoreLowBg
import com.example.ui.theme.ScoreLowBgDark
import com.example.ui.theme.ScoreLowFg
import com.example.ui.theme.ScoreLowFgDark
import kotlinx.coroutines.launch

private enum class RecapSort(val label: String) {
    ORDER("Urutan Absen"),
    HIGHEST("Nilai Tertinggi"),
    LOWEST("Nilai Terendah"),
    NAME("Nama A–Z")
}

private enum class RecapStatusFilter(val label: String) {
    ALL("Semua Status"),
    PASSED("Tuntas (≥ KKM)"),
    REMEDIAL("Remedial (< KKM)"),
    UNGRADED("Belum Dinilai")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecapScreen(
    snapshot: GradebookSnapshot,
    recaps: List<StudentRecap>,
    selectedClass: String,
    weights: CategoryWeights,
    onSelectClass: (String) -> Unit,
    onUpdateWeights: (CategoryWeights) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var sortMode by remember { mutableStateOf(RecapSort.ORDER) }
    var statusFilter by remember { mutableStateOf(RecapStatusFilter.ALL) }
    var showWeightSheet by remember { mutableStateOf(false) }

    val sortedRecaps = remember(recaps, sortMode, statusFilter) {
        val statusFiltered = when (statusFilter) {
            RecapStatusFilter.ALL -> recaps
            RecapStatusFilter.PASSED -> recaps.filter { it.finalScore != null && it.passedKkm }
            RecapStatusFilter.REMEDIAL -> recaps.filter { it.finalScore != null && !it.passedKkm }
            RecapStatusFilter.UNGRADED -> recaps.filter { it.finalScore == null }
        }
        when (sortMode) {
            RecapSort.ORDER -> statusFiltered
            RecapSort.HIGHEST -> statusFiltered.sortedByDescending { it.finalScore ?: -1.0 }
            RecapSort.LOWEST -> statusFiltered.sortedBy { it.finalScore ?: 101.0 }
            RecapSort.NAME -> statusFiltered.sortedBy { it.student.name.lowercase() }
        }
    }

    val gradedRecaps = remember(sortedRecaps) { sortedRecaps.filter { it.finalScore != null } }
    val avgScore = if (gradedRecaps.isNotEmpty()) gradedRecaps.mapNotNull { it.finalScore }.average() else null
    val highestScore = gradedRecaps.mapNotNull { it.finalScore }.maxOrNull()
    val tuntasCount = gradedRecaps.count { it.passedKkm }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = sortedRecaps.size,
        resetKey = Triple(selectedClass, sortMode, statusFilter)
    )
    val pagedRecaps = pagination.slice(sortedRecaps)
    val pageStartIndex = pagination.startIndex(sortedRecaps.size)

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Rekap Nilai (Skala 100)",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Tugas ${weights.tugasPercent}% • UH ${weights.uhPercent}% • UTS ${weights.utsPercent}% • UAS ${weights.uasPercent}% • KKM ${ScoreConverter.formatScore(weights.kkmThreshold)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = { showWeightSheet = true },
                modifier = Modifier.testTag("recap_weights_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Export & Copy CSV action bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val csv = ImportExportParsers.generateRecapCsv(
                        sortedRecaps,
                        snapshot.assessments,
                        snapshot.gradesByKey
                    )
                    clipboard.setText(AnnotatedString(csv))
                    onShowMessage("Rekap CSV berhasil disalin ke clipboard")
                },
                enabled = sortedRecaps.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("recap_copy_csv_button")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Salin CSV")
            }
            OutlinedButton(
                onClick = {
                    val csv = ImportExportParsers.generateRecapCsv(
                        sortedRecaps,
                        snapshot.assessments,
                        snapshot.gradesByKey
                    )
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Rekap Nilai PenGuru ($selectedClass)")
                        putExtra(Intent.EXTRA_TEXT, csv)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Bagikan Rekap Nilai CSV"))
                },
                enabled = sortedRecaps.isNotEmpty(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("recap_share_csv_button")
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bagikan CSV")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Single-row compact dropdown filters (Kelas, Status, Urutkan)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (snapshot.availableClasses.isNotEmpty()) {
                ClassFilterDropdown(
                    availableClasses = snapshot.availableClasses,
                    selectedClass = selectedClass,
                    onSelectClass = onSelectClass,
                    compact = true,
                    testTag = "recap_class_filter_dropdown",
                    modifier = Modifier.weight(1f)
                )
            }
            FilterDropdown(
                label = "Status",
                options = RecapStatusFilter.entries,
                selectedOption = statusFilter,
                optionLabel = { it.label },
                selectedValueLabel = { opt ->
                    when (opt) {
                        RecapStatusFilter.ALL -> "Semua"
                        RecapStatusFilter.PASSED -> "Tuntas"
                        RecapStatusFilter.REMEDIAL -> "Remedial"
                        RecapStatusFilter.UNGRADED -> "Belum"
                    }
                },
                onOptionSelected = { statusFilter = it },
                leadingIcon = Icons.Filled.FilterList,
                compact = true,
                testTag = "recap_status_filter_dropdown",
                modifier = Modifier.weight(1f)
            )
            FilterDropdown(
                label = "Urutkan",
                options = RecapSort.entries,
                selectedOption = sortMode,
                optionLabel = { it.label },
                selectedValueLabel = { opt ->
                    when (opt) {
                        RecapSort.ORDER -> "Urutan"
                        RecapSort.HIGHEST -> "Tertinggi"
                        RecapSort.LOWEST -> "Terendah"
                        RecapSort.NAME -> "Nama A–Z"
                    }
                },
                onOptionSelected = { sortMode = it },
                leadingIcon = Icons.Filled.SwapVert,
                compact = true,
                testTag = "recap_sort_dropdown",
                modifier = Modifier.weight(1f)
            )
        }

        // Summary KPI strip
        if (sortedRecaps.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RecapStatChip("Rata-rata", ScoreConverter.formatScore(avgScore), Modifier.weight(1f))
                RecapStatChip("Tertinggi", ScoreConverter.formatScore(highestScore), Modifier.weight(1f))
                RecapStatChip("Tuntas", "$tuntasCount/${gradedRecaps.size}", Modifier.weight(1f))
            }
        }

        if (sortedRecaps.isEmpty()) {
            EmptyStateIllustrationCard(
                title = "Belum Ada Rekap Nilai",
                subtitle = "Tambahkan siswa dan mulai mengisi nilai Tugas, UH, UTS, atau UAS untuk melihat rekap otomatis skala 0–100.",
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "recap_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = sortedRecaps.size,
                        itemLabel = "siswa",
                        testTagPrefix = "recap_top"
                    )
                }
                itemsIndexed(pagedRecaps, key = { _, r -> r.student.id }) { index, recap ->
                    val globalNumber = pageStartIndex + index + 1
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recap_card_${recap.student.id}")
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
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                                    ) {
                                        Text(
                                            text = "#$globalNumber",
                                            style = MonoScoreSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = recap.student.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = recap.student.className,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            if (recap.finalScore != null) {
                                                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                                                val (statusBg, statusFg, statusLabel) = if (recap.passedKkm) {
                                                    if (isDark) Triple(ScoreExcellentBgDark, ScoreExcellentFgDark, "Tuntas")
                                                    else Triple(ScoreExcellentBg, ScoreExcellentFg, "Tuntas")
                                                } else {
                                                    if (isDark) Triple(ScoreLowBgDark, ScoreLowFgDark, "Remedial")
                                                    else Triple(ScoreLowBg, ScoreLowFg, "Remedial")
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = statusBg
                                                ) {
                                                    Text(
                                                        text = statusLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = statusFg,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                ScoreBadge(
                                    score = recap.finalScore,
                                    kkm = weights.kkmThreshold,
                                    showPredicate = true
                                )
                            }

                            // Category breakdown row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MiniCategoryScore("Tugas", recap.tugasAvg, Modifier.weight(1f))
                                MiniCategoryScore("UH", recap.uhAvg, Modifier.weight(1f))
                                MiniCategoryScore("UTS", recap.utsAvg, Modifier.weight(1f))
                                MiniCategoryScore("UAS", recap.uasAvg, Modifier.weight(1f))
                            }
                        }
                    }
                }
                item(key = "recap_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = sortedRecaps.size,
                        itemLabel = "siswa",
                        testTagPrefix = "recap_bottom",
                        onPageChanged = {
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showWeightSheet) {
        WeightSettingsSheet(
            current = weights,
            onDismiss = { showWeightSheet = false },
            onSave = { updated ->
                onUpdateWeights(updated)
                showWeightSheet = false
            }
        )
    }
}

@Composable
private fun RecapStatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MonoScoreMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun MiniCategoryScore(
    label: String,
    score: Double?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = ScoreConverter.formatScore(score),
                style = MonoScoreSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeightSettingsSheet(
    current: CategoryWeights,
    onDismiss: () -> Unit,
    onSave: (CategoryWeights) -> Unit
) {
    var tugas by remember { mutableStateOf(current.tugasPercent.toString()) }
    var uh by remember { mutableStateOf(current.uhPercent.toString()) }
    var uts by remember { mutableStateOf(current.utsPercent.toString()) }
    var uas by remember { mutableStateOf(current.uasPercent.toString()) }
    var lainnya by remember { mutableStateOf(current.lainnyaPercent.toString()) }
    var kkm by remember { mutableStateOf(ScoreConverter.formatScore(current.kkmThreshold)) }

    val total = (tugas.toIntOrNull() ?: 0) +
        (uh.toIntOrNull() ?: 0) +
        (uts.toIntOrNull() ?: 0) +
        (uas.toIntOrNull() ?: 0) +
        (lainnya.toIntOrNull() ?: 0)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Pengaturan Bobot & KKM", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Nilai akhir (0–100) dihitung otomatis secara proporsional dari kategori yang sudah dinilai. Total bobot saat ini: $total%.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WeightField("Bobot Tugas (%)", tugas, { tugas = it }, Modifier.weight(1f))
                WeightField("Bobot UH (%)", uh, { uh = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WeightField("Bobot UTS (%)", uts, { uts = it }, Modifier.weight(1f))
                WeightField("Bobot UAS (%)", uas, { uas = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                WeightField("Bobot Lainnya (%)", lainnya, { lainnya = it }, Modifier.weight(1f))
                OutlinedTextField(
                    value = kkm,
                    onValueChange = { if (it.length <= 5) kkm = it },
                    label = { Text("KKM (0–100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        onSave(
                            CategoryWeights(
                                tugasPercent = (tugas.toIntOrNull() ?: 20).coerceIn(0, 100),
                                uhPercent = (uh.toIntOrNull() ?: 30).coerceIn(0, 100),
                                utsPercent = (uts.toIntOrNull() ?: 25).coerceIn(0, 100),
                                uasPercent = (uas.toIntOrNull() ?: 25).coerceIn(0, 100),
                                lainnyaPercent = (lainnya.toIntOrNull() ?: 0).coerceIn(0, 100),
                                kkmThreshold = (kkm.replace(",", ".").toDoubleOrNull() ?: 75.0).coerceIn(0.0, 100.0)
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("save_weights_button")
                ) {
                    Text("Simpan Pengaturan")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun WeightField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= 3 && input.all { it.isDigit() }) onValueChange(input)
        },
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    )
}
