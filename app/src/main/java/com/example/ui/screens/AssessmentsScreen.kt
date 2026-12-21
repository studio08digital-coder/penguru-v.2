package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Assessment
import com.example.data.AssessmentCategory
import com.example.data.ScaleType
import com.example.data.ScoreConverter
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
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.MonoScoreSmall
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssessmentsScreen(
    snapshot: GradebookSnapshot,
    suggestNextTitle: (AssessmentCategory) -> String,
    onCreateAssessment: (
        title: String,
        description: String,
        category: AssessmentCategory,
        scaleType: ScaleType,
        criteriaLabels: List<String>,
        weight: Double,
        kkm: Double,
        className: String
    ) -> Unit,
    onUpdateAssessment: (
        assessment: Assessment,
        title: String,
        description: String,
        category: AssessmentCategory,
        scaleType: ScaleType,
        criteriaLabels: List<String>,
        weight: Double,
        kkm: Double,
        className: String
    ) -> Unit,
    onDeleteAssessment: (Assessment) -> Unit,
    onDeleteAssessmentsBatch: (Set<String>) -> Unit,
    onCreateStarterPack: () -> Unit,
    onOpenAssessment: (Assessment) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by remember { mutableStateOf<AssessmentCategory?>(null) }
    var selectedClassFilter by remember { mutableStateOf(GradebookViewModel.ALL_CLASSES) }
    var showFormSheet by remember { mutableStateOf(false) }
    var editingAssessment by remember { mutableStateOf<Assessment?>(null) }
    var deletingAssessment by remember { mutableStateOf<Assessment?>(null) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedAssessmentIds by remember { mutableStateOf(setOf<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val categoryOptions = remember { listOf<AssessmentCategory?>(null) + AssessmentCategory.entries }

    val filteredAssessments = remember(snapshot.assessments, selectedCategory, selectedClassFilter) {
        snapshot.assessments.filter { item ->
            val categoryMatch = selectedCategory == null || item.categoryEnum == selectedCategory
            val classMatch = selectedClassFilter == GradebookViewModel.ALL_CLASSES ||
                item.className.isBlank() ||
                item.className.equals(selectedClassFilter, ignoreCase = true)
            categoryMatch && classMatch
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = filteredAssessments.size,
        resetKey = selectedCategory to selectedClassFilter
    )
    val pagedAssessments = pagination.slice(filteredAssessments)

    val filteredIds = remember(filteredAssessments) { filteredAssessments.map { it.id }.toSet() }
    val pageIds = remember(pagedAssessments) { pagedAssessments.map { it.id }.toSet() }

    LaunchedEffect(filteredIds) {
        selectedAssessmentIds = selectedAssessmentIds.intersect(filteredIds)
        if (filteredIds.isEmpty()) selectionMode = false
    }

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
                    text = "Daftar Penilaian",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Tugas, UH, UTS, UAS & berbagai format skala",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = {
                    editingAssessment = null
                    showFormSheet = true
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("create_assessment_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buat")
            }
        }

        // Neat Dropdown Filters + Selection Mode Toggle
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (snapshot.availableClasses.isNotEmpty()) {
                FilterDropdown(
                    label = "Filter Kategori",
                    options = categoryOptions,
                    selectedOption = selectedCategory,
                    optionLabel = { cat ->
                        if (cat == null) "Semua Kategori (${snapshot.assessments.size})"
                        else "${cat.label} (${snapshot.assessments.count { it.categoryEnum == cat }})"
                    },
                    onOptionSelected = { selectedCategory = it },
                    leadingIcon = Icons.Filled.Category,
                    testTag = "assessments_category_filter_dropdown"
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClassFilterDropdown(
                        availableClasses = snapshot.availableClasses,
                        selectedClass = selectedClassFilter,
                        onSelectClass = { selectedClassFilter = it },
                        testTag = "assessments_class_filter_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                    if (filteredAssessments.isNotEmpty()) {
                        SelectionModeToggleButton(
                            isSelectionMode = selectionMode,
                            onToggle = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedAssessmentIds = emptySet()
                            },
                            testTag = "assessments_selection_toggle"
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterDropdown(
                        label = "Filter Kategori",
                        options = categoryOptions,
                        selectedOption = selectedCategory,
                        optionLabel = { cat ->
                            if (cat == null) "Semua Kategori (${snapshot.assessments.size})"
                            else "${cat.label} (${snapshot.assessments.count { it.categoryEnum == cat }})"
                        },
                        onOptionSelected = { selectedCategory = it },
                        leadingIcon = Icons.Filled.Category,
                        testTag = "assessments_category_filter_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                    if (filteredAssessments.isNotEmpty()) {
                        SelectionModeToggleButton(
                            isSelectionMode = selectionMode,
                            onToggle = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedAssessmentIds = emptySet()
                            },
                            testTag = "assessments_selection_toggle"
                        )
                    }
                }
            }

            BulkSelectionActionBar(
                visible = selectionMode && filteredAssessments.isNotEmpty(),
                selectedCount = selectedAssessmentIds.size,
                pageSelectableIds = pageIds,
                allSelectableIds = filteredIds,
                selectedIds = selectedAssessmentIds,
                itemLabel = "penilaian",
                onToggleSelectPage = {
                    val allPageSelected = pageIds.isNotEmpty() && pageIds.all { it in selectedAssessmentIds }
                    selectedAssessmentIds = if (allPageSelected) {
                        selectedAssessmentIds - pageIds
                    } else {
                        selectedAssessmentIds + pageIds
                    }
                },
                onToggleSelectAll = {
                    val allSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedAssessmentIds }
                    selectedAssessmentIds = if (allSelected) emptySet() else filteredIds
                },
                onDeleteSelected = {
                    if (selectedAssessmentIds.isNotEmpty()) showBulkDeleteConfirm = true
                },
                onExitSelectionMode = {
                    selectionMode = false
                    selectedAssessmentIds = emptySet()
                },
                testTagPrefix = "assessments"
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (filteredAssessments.isEmpty()) {
            EmptyStateIllustrationCard(
                title = if (snapshot.assessments.isEmpty()) "Belum Ada Penilaian" else "Kategori Masih Kosong",
                subtitle = "Tambahkan Tugas 1, Tugas 2, UH 1, UH 2, UH 3, UTS, UAS dengan pilihan format 0–100, skala 1–5, checklist Ya/Tidak, indikator, atau huruf.",
                primaryActionLabel = "Buat Penilaian Baru",
                onPrimaryAction = {
                    editingAssessment = null
                    showFormSheet = true
                },
                secondaryActionLabel = if (snapshot.assessments.isEmpty()) "Buat Paket Standar Otomatis" else null,
                onSecondaryAction = if (snapshot.assessments.isEmpty()) onCreateStarterPack else null,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "assessments_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredAssessments.size,
                        itemLabel = "penilaian",
                        testTagPrefix = "assessments_top"
                    )
                }
                items(pagedAssessments, key = { it.id }) { assessment ->
                    val targetStudents = if (assessment.className.isBlank()) {
                        snapshot.students
                    } else {
                        snapshot.students.filter { it.className.equals(assessment.className, ignoreCase = true) }
                    }
                    val graded = targetStudents.mapNotNull { st ->
                        snapshot.gradesByKey["${assessment.id}_${st.id}"]
                    }
                    val avg = if (graded.isNotEmpty()) graded.map { it.normalizedScore }.average() else null
                    val progress = if (targetStudents.isNotEmpty()) {
                        graded.size.toFloat() / targetStudents.size.toFloat()
                    } else 0f
                    val isSelected = assessment.id in selectedAssessmentIds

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
                            .clickable {
                                if (selectionMode) {
                                    selectedAssessmentIds = if (isSelected) {
                                        selectedAssessmentIds - assessment.id
                                    } else {
                                        selectedAssessmentIds + assessment.id
                                    }
                                } else {
                                    onOpenAssessment(assessment)
                                }
                            }
                            .testTag("assessment_card_${assessment.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            selectedAssessmentIds = if (checked) {
                                                selectedAssessmentIds + assessment.id
                                            } else {
                                                selectedAssessmentIds - assessment.id
                                            }
                                        },
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .testTag("assessment_checkbox_${assessment.id}")
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CategoryPill(assessment.categoryEnum)
                                        ScalePill(assessment.scaleTypeEnum)
                                        if (assessment.className.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                                            ) {
                                                Text(
                                                    text = assessment.className,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = assessment.title,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (assessment.description.isNotBlank()) {
                                        Text(
                                            text = assessment.description,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    Text(
                                        text = if (selectionMode) {
                                            "KKM ${ScoreConverter.formatScore(assessment.kkm)} • Ketuk untuk memilih"
                                        } else {
                                            "KKM ${ScoreConverter.formatScore(assessment.kkm)} • Ketuk untuk input nilai"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ScoreBadge(score = avg, kkm = assessment.kkm)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = MaterialTheme.colorScheme.secondary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Text(
                                    text = "${graded.size}/${targetStudents.size}",
                                    style = MonoScoreSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!selectionMode) {
                                    IconButton(
                                        onClick = {
                                            editingAssessment = assessment
                                            showFormSheet = true
                                        },
                                        modifier = Modifier.testTag("edit_assessment_${assessment.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = stringResource(R.string.cd_edit_item),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { deletingAssessment = assessment },
                                        modifier = Modifier.testTag("delete_assessment_${assessment.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_item),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "assessments_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredAssessments.size,
                        itemLabel = "penilaian",
                        testTagPrefix = "assessments_bottom",
                        onPageChanged = {
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    if (showFormSheet) {
        AssessmentFormSheet(
            initialAssessment = editingAssessment,
            availableClasses = snapshot.availableClasses,
            suggestNextTitle = suggestNextTitle,
            onDismiss = { showFormSheet = false },
            onSave = { title, description, category, scaleType, criteria, weight, kkm, className ->
                val target = editingAssessment
                if (target == null) {
                    onCreateAssessment(title, description, category, scaleType, criteria, weight, kkm, className)
                } else {
                    onUpdateAssessment(target, title, description, category, scaleType, criteria, weight, kkm, className)
                }
                showFormSheet = false
            }
        )
    }

    deletingAssessment?.let { assessment ->
        AlertDialog(
            onDismissRequest = { deletingAssessment = null },
            title = { Text("Hapus Penilaian?") },
            text = { Text("Penilaian \"${assessment.title}\" beserta seluruh nilai siswa di dalamnya akan dihapus permanen.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAssessment(assessment)
                        deletingAssessment = null
                    },
                    modifier = Modifier.testTag("confirm_delete_assessment")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAssessment = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showBulkDeleteConfirm && selectedAssessmentIds.isNotEmpty()) {
        val count = selectedAssessmentIds.size
        BulkDeleteConfirmDialog(
            title = "Hapus $count Penilaian Terpilih?",
            message = "Sebanyak $count penilaian terpilih beserta seluruh nilai siswa di dalamnya akan dihapus permanen. Tindakan ini tidak dapat dibatalkan.",
            confirmLabel = "Hapus ($count)",
            onConfirm = {
                onDeleteAssessmentsBatch(selectedAssessmentIds)
                selectedAssessmentIds = emptySet()
                selectionMode = false
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false },
            confirmTestTag = "confirm_bulk_delete_assessments"
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AssessmentFormSheet(
    initialAssessment: Assessment?,
    availableClasses: List<String>,
    suggestNextTitle: (AssessmentCategory) -> String,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        description: String,
        category: AssessmentCategory,
        scaleType: ScaleType,
        criteriaLabels: List<String>,
        weight: Double,
        kkm: Double,
        className: String
    ) -> Unit
) {
    var category by remember { mutableStateOf(initialAssessment?.categoryEnum ?: AssessmentCategory.TUGAS) }
    var title by remember {
        mutableStateOf(initialAssessment?.title ?: suggestNextTitle(AssessmentCategory.TUGAS))
    }
    var description by remember { mutableStateOf(initialAssessment?.description ?: "") }
    var userEditedTitle by remember { mutableStateOf(initialAssessment != null) }
    var scaleType by remember { mutableStateOf(initialAssessment?.scaleTypeEnum ?: ScaleType.SCALE_100) }
    var kkmText by remember { mutableStateOf(ScoreConverter.formatScore(initialAssessment?.kkm ?: 75.0)) }
    var selectedClass by remember { mutableStateOf(initialAssessment?.className ?: "") }

    val criteriaList = remember {
        mutableStateListOf<String>().apply {
            val initial = initialAssessment?.criteriaLabels.orEmpty()
            if (initial.isNotEmpty()) {
                addAll(initial)
            } else {
                addAll(listOf("Ketepatan Waktu", "Kelengkapan", "Kerapian", "Kemandirian"))
            }
        }
    }
    var newCriterion by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (initialAssessment == null) "Buat Penilaian Baru" else "Ubah Penilaian",
                style = MaterialTheme.typography.headlineSmall
            )

            // 1. Category selector dropdown
            FilterDropdown(
                label = "Kategori Penilaian",
                options = AssessmentCategory.entries,
                selectedOption = category,
                optionLabel = { it.label },
                onOptionSelected = { cat ->
                    category = cat
                    if (!userEditedTitle) {
                        title = suggestNextTitle(cat)
                    }
                },
                leadingIcon = Icons.Filled.Category,
                testTag = "form_category_dropdown"
            )

            // 2. Title & Description input
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(80)
                    userEditedTitle = true
                },
                label = { Text("Nama Penilaian *") },
                placeholder = { Text("Contoh: Tugas 1, UH 1, UTS, UAS") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("assessment_title_input")
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it.take(150) },
                label = { Text("Keterangan / Materi (Opsional)") },
                placeholder = { Text("Contoh: Hakikat Fisika, Bab 1 Pengukuran, dst.") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("assessment_description_input")
            )

            // 3. Scale / Format selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Format Penilaian (Otomatis dikonversi ke Skala 100)", style = MaterialTheme.typography.labelLarge)
                ScaleType.entries.forEach { option ->
                    val selected = scaleType == option
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { scaleType = option }
                            .testTag("form_scale_${option.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = option.helperHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 4. Criteria editor when CHECKLIST_CRITERIA is selected
            if (scaleType == ScaleType.CHECKLIST_CRITERIA) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Daftar Indikator Checklist (${criteriaList.size}/10)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        criteriaList.forEachIndexed { idx, label ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${idx + 1}. $label",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (criteriaList.size > 1) {
                                    IconButton(onClick = { criteriaList.removeAt(idx) }) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Hapus indikator",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                        if (criteriaList.size < 10) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newCriterion,
                                    onValueChange = { newCriterion = it.take(60) },
                                    placeholder = { Text("Tambah indikator...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (newCriterion.isNotBlank() && criteriaList.size < 10) {
                                            criteriaList.add(newCriterion.trim())
                                            newCriterion = ""
                                        }
                                    },
                                    modifier = Modifier.height(50.dp)
                                ) {
                                    Text("Tambah")
                                }
                            }
                        }
                    }
                }
            }

            // 5. KKM & Target Class
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = kkmText,
                    onValueChange = { input ->
                        if (input.length <= 5) kkmText = input
                    },
                    label = { Text("KKM (0–100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("assessment_kkm_input")
                )
            }

            if (availableClasses.isNotEmpty()) {
                val targetClassOptions = remember(availableClasses) { listOf("") + availableClasses }
                FilterDropdown(
                    label = "Target Kelas",
                    options = targetClassOptions,
                    selectedOption = if (selectedClass in targetClassOptions) selectedClass else "",
                    optionLabel = { if (it.isBlank()) "Semua Kelas" else it },
                    onOptionSelected = { selectedClass = it },
                    leadingIcon = Icons.Filled.School,
                    testTag = "form_target_class_dropdown"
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
                        val safeTitle = title.trim()
                        if (safeTitle.isNotEmpty()) {
                            val kkm = kkmText.replace(",", ".").toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 75.0
                            val finalCriteria = if (scaleType == ScaleType.CHECKLIST_CRITERIA) {
                                criteriaList.toList()
                            } else {
                                emptyList()
                            }
                            onSave(safeTitle, description.trim(), category, scaleType, finalCriteria, 1.0, kkm, selectedClass)
                        }
                    },
                    enabled = title.isNotBlank(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("assessment_save_button")
                ) {
                    Text("Simpan Penilaian")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
