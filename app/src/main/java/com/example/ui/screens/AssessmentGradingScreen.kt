package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Assessment
import com.example.data.GradeRecord
import com.example.data.GradebookRepository
import com.example.data.ImportExportParsers
import com.example.data.ParsedGradeRow
import com.example.data.ScaleType
import com.example.data.ScoreConverter
import com.example.data.Student
import com.example.ui.GradebookSnapshot
import com.example.ui.GradebookViewModel
import com.example.ui.components.BulkDeleteConfirmDialog
import com.example.ui.components.BulkSelectionActionBar
import com.example.ui.components.CategoryPill
import com.example.ui.components.ClassFilterDropdown
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.FilterDropdown
import com.example.ui.components.ScalePill
import com.example.ui.components.ScoreBadge
import com.example.ui.components.SelectionModeToggleButton
import com.example.ui.components.ThemeModeToggleIconButton
import com.example.ui.components.ThreeWayInputStrip
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.readTextFromUri
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.MonoScoreMedium
import com.example.ui.theme.MonoScoreSmall
import kotlinx.coroutines.launch

private enum class GradingStatusFilter(val label: String) {
    ALL("Semua Siswa"),
    GRADED("Sudah Dinilai"),
    UNGRADED("Belum Dinilai")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssessmentGradingScreen(
    assessment: Assessment,
    snapshot: GradebookSnapshot,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onBack: () -> Unit,
    onSaveGrade: (studentId: String, rawValue: String, normalizedScore: Double, notes: String, existsInStore: Boolean) -> Unit,
    onSaveGradesBatch: (rows: List<ParsedGradeRow>, existingGradeIds: Set<String>) -> Unit,
    onMarkAllChecklist: (students: List<Student>, yes: Boolean, existingGradeIds: Set<String>) -> Unit,
    onDeleteGradesBatch: (studentIds: Set<String>) -> Unit,
    onNavigateToStudents: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val baseTargetStudents = remember(snapshot.students, assessment.className) {
        if (assessment.className.isBlank()) snapshot.students
        else snapshot.students.filter { it.className.equals(assessment.className, ignoreCase = true) }
    }

    val defaultGradingClass = remember(snapshot.availableClasses, snapshot.generalSettings.allAssignedClasses) {
        val preferred = snapshot.generalSettings.allAssignedClasses.firstNotNullOfOrNull { pref ->
            snapshot.availableClasses.firstOrNull { it.equals(pref, ignoreCase = true) }
        }
        preferred ?: snapshot.availableClasses.firstOrNull() ?: GradebookViewModel.ALL_CLASSES
    }
    var selectedClassFilter by remember(assessment.id) { mutableStateOf(defaultGradingClass) }
    var statusFilter by remember(assessment.id) { mutableStateOf(GradingStatusFilter.ALL) }

    var selectionMode by remember(assessment.id) { mutableStateOf(false) }
    var selectedStudentIds by remember(assessment.id) { mutableStateOf(setOf<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val targetStudents = remember(baseTargetStudents, selectedClassFilter, statusFilter, snapshot.gradesByKey, assessment.id) {
        baseTargetStudents.filter { student ->
            val classMatch = assessment.className.isNotBlank() ||
                selectedClassFilter == GradebookViewModel.ALL_CLASSES ||
                student.className.equals(selectedClassFilter, ignoreCase = true)
            val hasGrade = snapshot.gradesByKey.containsKey(
                GradebookRepository.gradeDocumentId(assessment.id, student.id)
            )
            val statusMatch = when (statusFilter) {
                GradingStatusFilter.ALL -> true
                GradingStatusFilter.GRADED -> hasGrade
                GradingStatusFilter.UNGRADED -> !hasGrade
            }
            classMatch && statusMatch
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = targetStudents.size,
        resetKey = Triple(assessment.id, selectedClassFilter, statusFilter)
    )
    val pagedStudents = pagination.slice(targetStudents)
    val pageStartIndex = pagination.startIndex(targetStudents.size)

    val existingGradeIds = remember(snapshot.grades) { snapshot.grades.map { it.id }.toSet() }
    val gradedList = remember(baseTargetStudents, snapshot.gradesByKey, assessment.id) {
        baseTargetStudents.mapNotNull { st ->
            snapshot.gradesByKey[GradebookRepository.gradeDocumentId(assessment.id, st.id)]
        }
    }
    val averageScore = if (gradedList.isNotEmpty()) gradedList.map { it.normalizedScore }.average() else null

    val allGradedFilteredIds = remember(targetStudents, snapshot.gradesByKey, assessment.id) {
        targetStudents.filter { st ->
            snapshot.gradesByKey.containsKey(GradebookRepository.gradeDocumentId(assessment.id, st.id))
        }.map { it.id }.toSet()
    }
    val pageGradedIds = remember(pagedStudents, snapshot.gradesByKey, assessment.id) {
        pagedStudents.filter { st ->
            snapshot.gradesByKey.containsKey(GradebookRepository.gradeDocumentId(assessment.id, st.id))
        }.map { it.id }.toSet()
    }

    LaunchedEffect(allGradedFilteredIds) {
        selectedStudentIds = selectedStudentIds.intersect(allGradedFilteredIds)
        if (allGradedFilteredIds.isEmpty()) selectionMode = false
    }

    var showBulkGradeSheet by remember { mutableStateOf(false) }
    var bulkSheetTitle by remember { mutableStateOf("Copas Nilai Siswa") }
    var bulkRawText by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            readTextFromUri(context, uri)
                .onSuccess { content ->
                    bulkSheetTitle = "Pratinjau Upload File Nilai"
                    bulkRawText = content
                    showBulkGradeSheet = true
                }
                .onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Gagal membaca file nilai.")
                }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = assessment.displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${gradedList.size}/${baseTargetStudents.size} siswa dinilai • Rata-rata ${ScoreConverter.formatScore(averageScore)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("grading_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            },
            actions = {
                ScoreBadge(
                    score = averageScore,
                    kkm = assessment.kkm,
                    modifier = Modifier.padding(end = 4.dp)
                )
                ThemeModeToggleIconButton(
                    isDarkTheme = isDarkTheme,
                    onToggle = onToggleTheme,
                    modifier = Modifier.padding(end = 4.dp),
                    testTag = "grading_theme_mode_toggle_button"
                )
            },
            windowInsets = WindowInsets(0, 0, 0, 0),
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        // Format summary + Copas / Upload controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CategoryPill(assessment.categoryEnum)
                ScalePill(assessment.scaleTypeEnum)
                Text(
                    text = "KKM ${ScoreConverter.formatScore(assessment.kkm)} → Skala 100",
                    style = MonoScoreSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (assessment.description.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Keterangan / Materi: ${assessment.description}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            ThreeWayInputStrip(
                pasteLabel = "Copas Nilai",
                uploadLabel = "Upload CSV",
                onManualClick = null, // Manual input is inline directly below!
                onPasteClick = {
                    bulkSheetTitle = "Copas Nilai (${assessment.scaleTypeEnum.shortLabel})"
                    bulkRawText = ""
                    showBulkGradeSheet = true
                },
                onUploadClick = {
                    filePickerLauncher.launch(
                        arrayOf("text/csv", "text/plain", "text/comma-separated-values", "application/csv", "*/*")
                    )
                },
                tagPrefix = "grade"
            )

            if (assessment.scaleTypeEnum == ScaleType.CHECKLIST_YES_NO && targetStudents.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { onMarkAllChecklist(targetStudents, true, existingGradeIds) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mark_all_yes_button")
                    ) {
                        Icon(Icons.Filled.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Semua Ya (100)")
                    }
                    OutlinedButton(
                        onClick = { onMarkAllChecklist(targetStudents, false, existingGradeIds) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mark_all_no_button")
                    ) {
                        Text("Semua Tidak (0)")
                    }
                }
            }

            // Neat dropdown filters + bulk grade delete toggle
            if (baseTargetStudents.isNotEmpty()) {
                val showClassDropdown = assessment.className.isBlank() && snapshot.availableClasses.size > 1
                if (showClassDropdown) {
                    ClassFilterDropdown(
                        availableClasses = snapshot.availableClasses,
                        selectedClass = selectedClassFilter,
                        onSelectClass = { selectedClassFilter = it },
                        testTag = "grading_class_filter_dropdown"
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterDropdown(
                        label = "Filter Status Nilai",
                        options = GradingStatusFilter.entries,
                        selectedOption = statusFilter,
                        optionLabel = { it.label },
                        onOptionSelected = { statusFilter = it },
                        leadingIcon = Icons.Filled.FilterList,
                        testTag = "grading_status_filter_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                    if (allGradedFilteredIds.isNotEmpty()) {
                        SelectionModeToggleButton(
                            isSelectionMode = selectionMode,
                            onToggle = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedStudentIds = emptySet()
                            },
                            testTag = "grading_selection_toggle"
                        )
                    }
                }

                BulkSelectionActionBar(
                    visible = selectionMode && allGradedFilteredIds.isNotEmpty(),
                    selectedCount = selectedStudentIds.size,
                    pageSelectableIds = pageGradedIds,
                    allSelectableIds = allGradedFilteredIds,
                    selectedIds = selectedStudentIds,
                    itemLabel = "nilai",
                    deleteActionLabel = "Hapus",
                    onToggleSelectPage = {
                        val allPageSelected = pageGradedIds.isNotEmpty() && pageGradedIds.all { it in selectedStudentIds }
                        selectedStudentIds = if (allPageSelected) {
                            selectedStudentIds - pageGradedIds
                        } else {
                            selectedStudentIds + pageGradedIds
                        }
                    },
                    onToggleSelectAll = {
                        val allSelected = allGradedFilteredIds.isNotEmpty() && allGradedFilteredIds.all { it in selectedStudentIds }
                        selectedStudentIds = if (allSelected) emptySet() else allGradedFilteredIds
                    },
                    onDeleteSelected = {
                        if (selectedStudentIds.isNotEmpty()) showBulkDeleteConfirm = true
                    },
                    onExitSelectionMode = {
                        selectionMode = false
                        selectedStudentIds = emptySet()
                    },
                    testTagPrefix = "grading"
                )
            }
        }

        if (targetStudents.isEmpty()) {
            EmptyStateIllustrationCard(
                title = if (baseTargetStudents.isEmpty()) "Belum Ada Siswa di Kelas Ini" else "Tidak Ada Siswa Sesuai Filter",
                subtitle = if (baseTargetStudents.isEmpty()) {
                    "Tambahkan data siswa terlebih dahulu melalui tab Siswa (Manual, Copas, atau Upload File) untuk mulai menginput nilai."
                } else {
                    "Ubah filter kelas atau status nilai untuk melihat siswa lainnya."
                },
                primaryActionLabel = if (baseTargetStudents.isEmpty()) "Buka Daftar Siswa" else "Reset Filter",
                onPrimaryAction = if (baseTargetStudents.isEmpty()) onNavigateToStudents else ({
                    selectedClassFilter = GradebookViewModel.ALL_CLASSES
                    statusFilter = GradingStatusFilter.ALL
                }),
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "grading_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = targetStudents.size,
                        itemLabel = "siswa",
                        testTagPrefix = "grading_top"
                    )
                }
                itemsIndexed(pagedStudents, key = { _, st -> st.id }) { index, student ->
                    val globalIndex = pageStartIndex + index
                    val gradeKey = GradebookRepository.gradeDocumentId(assessment.id, student.id)
                    val existingGrade = snapshot.gradesByKey[gradeKey]
                    val isSelected = student.id in selectedStudentIds
                    StudentGradeInputCard(
                        index = globalIndex,
                        student = student,
                        assessment = assessment,
                        grade = existingGrade,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        onToggleSelect = {
                            if (existingGrade != null) {
                                selectedStudentIds = if (isSelected) {
                                    selectedStudentIds - student.id
                                } else {
                                    selectedStudentIds + student.id
                                }
                            }
                        },
                        onSave = { raw, score, notes ->
                            onSaveGrade(student.id, raw, score, notes, existingGrade != null)
                        }
                    )
                }
                item(key = "grading_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = targetStudents.size,
                        itemLabel = "siswa",
                        testTagPrefix = "grading_bottom",
                        onPageChanged = {
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    )
                }
                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }

    if (showBulkGradeSheet) {
        GradeBulkImportSheet(
            title = bulkSheetTitle,
            initialText = bulkRawText,
            assessment = assessment,
            students = baseTargetStudents,
            onDismiss = { showBulkGradeSheet = false },
            onImport = { matchedRows ->
                onSaveGradesBatch(matchedRows, existingGradeIds)
                showBulkGradeSheet = false
            }
        )
    }

    if (showBulkDeleteConfirm && selectedStudentIds.isNotEmpty()) {
        val count = selectedStudentIds.size
        BulkDeleteConfirmDialog(
            title = "Hapus $count Nilai Terpilih?",
            message = "Nilai untuk $count siswa terpilih pada penilaian \"${assessment.title}\" akan dikosongkan permanen.",
            confirmLabel = "Hapus ($count)",
            onConfirm = {
                onDeleteGradesBatch(selectedStudentIds)
                selectedStudentIds = emptySet()
                selectionMode = false
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false },
            confirmTestTag = "confirm_bulk_delete_grades"
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudentGradeInputCard(
    index: Int,
    student: Student,
    assessment: Assessment,
    grade: GradeRecord?,
    selectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onSave: (rawValue: String, normalizedScore: Double, notes: String) -> Unit
) {
    val scale = assessment.scaleTypeEnum
    val currentNotes = grade?.notes.orEmpty()
    var showNoteDialog by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selectionMode && isSelected) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selectionMode && isSelected) 1.5.dp else 1.dp,
            color = if (selectionMode && isSelected) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (selectionMode && grade != null) {
                    Modifier.clickable { onToggleSelect() }
                } else {
                    Modifier
                }
            )
            .testTag("grading_row_${student.id}")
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectionMode) {
                        Checkbox(
                            checked = isSelected,
                            enabled = grade != null,
                            onCheckedChange = { onToggleSelect() },
                            modifier = Modifier.testTag("grade_checkbox_${student.id}")
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = String.format("%02d", index + 1),
                            style = MonoScoreSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = student.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append(student.className)
                                if (student.nis.isNotBlank()) append(" • ${student.nis}")
                                if (selectionMode && grade == null) append(" • Belum ada nilai")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (grade != null && !selectionMode) {
                        IconButton(
                            onClick = { showNoteDialog = true },
                            modifier = Modifier.testTag("grade_note_button_${student.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditNote,
                                contentDescription = "Tambah keterangan nilai siswa",
                                tint = if (currentNotes.isNotBlank()) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    ScoreBadge(score = grade?.normalizedScore, kkm = assessment.kkm)
                }
            }

            if (currentNotes.isNotBlank()) {
                Text(
                    text = "Keterangan: $currentNotes",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            if (!selectionMode) {

            when (scale) {
                ScaleType.SCALE_100 -> {
                    Scale100InlineControl(
                        studentId = student.id,
                        currentScore = grade?.normalizedScore,
                        onCommit = { score ->
                            onSave(ScoreConverter.formatScore(score), score, currentNotes)
                        }
                    )
                }

                ScaleType.SCALE_1_5 -> {
                    val selectedInt = grade?.rawValue?.toIntOrNull()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        (1..5).forEach { level ->
                            val isSelected = selectedInt == level
                            Button(
                                onClick = {
                                    onSave(level.toString(), ScoreConverter.scale1To5To100(level), currentNotes)
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(0.dp),
                                colors = if (isSelected) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("scale5_${student.id}_$level")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(level.toString(), style = MonoScoreMedium)
                                    Text(
                                        text = "${level * 20}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                ScaleType.CHECKLIST_YES_NO -> {
                    val isYes = grade != null && (grade.rawValue.equals("YA", ignoreCase = true) || grade.normalizedScore >= 50.0)
                    val isNo = grade != null && !isYes
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onSave("YA", 100.0, currentNotes) },
                            shape = RoundedCornerShape(12.dp),
                            colors = if (isYes) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("check_yes_${student.id}")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ya (100)")
                        }
                        Button(
                            onClick = { onSave("TIDAK", 0.0, currentNotes) },
                            shape = RoundedCornerShape(12.dp),
                            colors = if (isNo) {
                                ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError
                                )
                            } else {
                                ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("check_no_${student.id}")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tidak (0)")
                        }
                    }
                }

                ScaleType.CHECKLIST_CRITERIA -> {
                    val labels = assessment.criteriaLabels.ifEmpty {
                        listOf("Ketepatan", "Kelengkapan", "Kerapian", "Kemandirian")
                    }
                    val checkedSet = remember(grade?.rawValue) {
                        ScoreConverter.decodeCriteriaBits(grade?.rawValue.orEmpty())
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        labels.forEachIndexed { idx, criterion ->
                            val isChecked = idx in checkedSet
                            FilterChip(
                                selected = isChecked,
                                onClick = {
                                    val updated = checkedSet.toMutableSet().apply {
                                        if (isChecked) remove(idx) else add(idx)
                                    }
                                    val encoded = ScoreConverter.encodeCriteriaBits(updated, labels.size)
                                    val score = ScoreConverter.criteriaChecklistTo100(updated, labels.size)
                                    onSave(encoded, score, currentNotes)
                                },
                                label = { Text(criterion) },
                                leadingIcon = if (isChecked) {
                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.testTag("criteria_${student.id}_$idx")
                            )
                        }
                    }
                }

                ScaleType.GRADE_LETTER -> {
                    val selectedLetter = grade?.rawValue?.uppercase()
                    val letters = listOf("A" to 95.0, "B" to 82.0, "C" to 70.0, "D" to 55.0, "E" to 40.0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        letters.forEach { (letter, score) ->
                            val isSelected = selectedLetter == letter
                            Button(
                                onClick = { onSave(letter, score, currentNotes) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(0.dp),
                                colors = if (isSelected) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("letter_${student.id}_$letter")
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(letter, style = MonoScoreMedium)
                                    Text("${score.toInt()}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showNoteDialog && grade != null) {
        var noteText by remember(grade.notes) { mutableStateOf(grade.notes) }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Keterangan Nilai — ${student.name}") },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(200) },
                    label = { Text("Catatan / Keterangan") },
                    placeholder = { Text("Contoh: Remedial bab 1, sangat rapi, tepat waktu") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grade_note_input_${student.id}")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSave(grade.rawValue, grade.normalizedScore, noteText.trim())
                        showNoteDialog = false
                    },
                    modifier = Modifier.testTag("grade_note_save_${student.id}")
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Scale100InlineControl(
    studentId: String,
    currentScore: Double?,
    onCommit: (Double) -> Unit
) {
    var textValue by remember(currentScore) {
        mutableStateOf(if (currentScore != null) ScoreConverter.formatScore(currentScore) else "")
    }
    val parsed = textValue.replace(",", ".").toDoubleOrNull()
    val isValid = parsed != null && parsed in 0.0..100.0
    val isDirty = isValid && parsed != currentScore

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = textValue,
                onValueChange = { input ->
                    if (input.length <= 6) textValue = input
                },
                placeholder = { Text("0 – 100") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (isValid && parsed != null) onCommit(parsed)
                    }
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("score100_input_$studentId")
            )
            Button(
                onClick = { if (isValid && parsed != null) onCommit(parsed) },
                enabled = isDirty || (isValid && currentScore == null),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("score100_save_$studentId")
            ) {
                Text("Simpan")
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(100, 90, 85, 80, 75, 70).forEach { preset ->
                FilterChip(
                    selected = currentScore == preset.toDouble(),
                    onClick = {
                        textValue = preset.toString()
                        onCommit(preset.toDouble())
                    },
                    label = { Text("$preset", style = MonoScoreSmall) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradeBulkImportSheet(
    title: String,
    initialText: String,
    assessment: Assessment,
    students: List<Student>,
    onDismiss: () -> Unit,
    onImport: (List<ParsedGradeRow>) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var rawText by remember(initialText) { mutableStateOf(initialText) }

    val parsedGrades = remember(rawText, students, assessment.scaleType, assessment.criteriaLabels) {
        ImportExportParsers.parseGrades(
            rawText = rawText,
            students = students,
            scaleType = assessment.scaleTypeEnum,
            criteriaCount = assessment.criteriaLabels.size
        )
    }

    val formatExample = remember(assessment.scaleTypeEnum) {
        when (assessment.scaleTypeEnum) {
            ScaleType.SCALE_100 -> "85\n90\n78\n(atau: Nama Siswa, 88)"
            ScaleType.SCALE_1_5 -> "5\n4\n3\n(atau: Nama Siswa, 4)"
            ScaleType.CHECKLIST_YES_NO -> "Ya\nTidak\nYa\n(atau: Nama Siswa, Ya)"
            ScaleType.CHECKLIST_CRITERIA -> "4/4\n3/4\n2/4\n(atau: 1;1;0;1)"
            ScaleType.GRADE_LETTER -> "A\nB\nC\n(atau: Nama Siswa, A)"
        }
    }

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
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Tempel 1 kolom nilai saja (otomatis mengikuti urutan daftar siswa) atau format 'Nama/NIS, Nilai' dari Excel/CSV. Nilai otomatis dikonversi ke skala 0–100.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) rawText = pasted
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("bulk_grade_clipboard_button")
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tempel Clipboard")
                }
            }

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("Tempel Data Nilai di Sini") },
                placeholder = { Text(formatExample) },
                minLines = 5,
                maxLines = 9,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bulk_grade_text_input")
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Pratinjau Cocok: ${parsedGrades.size} dari ${students.size} siswa",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (parsedGrades.isEmpty()) {
                        Text(
                            text = "Belum ada nilai yang cocok. Pastikan format sesuai (${assessment.scaleTypeEnum.shortLabel}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        parsedGrades.take(6).forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${row.student.name} (${row.matchReason})",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${row.rawInput} → ${ScoreConverter.formatScore(row.normalizedScore)}",
                                    style = MonoScoreSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (parsedGrades.size > 6) {
                            Text(
                                text = "...dan ${parsedGrades.size - 6} nilai lainnya",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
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
                    onClick = { onImport(parsedGrades) },
                    enabled = parsedGrades.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("bulk_grade_confirm_button")
                ) {
                    Text("Simpan ${parsedGrades.size} Nilai")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
