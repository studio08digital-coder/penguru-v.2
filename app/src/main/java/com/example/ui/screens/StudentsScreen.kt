package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ImportExportParsers
import com.example.data.ParsedStudentRow
import com.example.data.ScoreConverter
import com.example.data.Student
import com.example.data.StudentRecap
import com.example.ui.GradebookSnapshot
import com.example.ui.GradebookViewModel
import com.example.ui.components.BulkDeleteConfirmDialog
import com.example.ui.components.BulkSelectionActionBar
import com.example.ui.components.CategoryPill
import com.example.ui.components.ClassFilterDropdown
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.ExpandableSearchField
import com.example.ui.components.ScoreBadge
import com.example.ui.components.SearchIconToggleButton
import com.example.ui.components.SelectionModeToggleButton
import com.example.ui.components.ThreeWayInputStrip
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.readTextFromUri
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.MonoScoreSmall
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentsScreen(
    snapshot: GradebookSnapshot,
    recaps: List<StudentRecap>,
    selectedClass: String,
    kkmThreshold: Double,
    onSelectClass: (String) -> Unit,
    onAddStudent: (name: String, nis: String, className: String) -> Unit,
    onImportStudents: (List<ParsedStudentRow>) -> Unit,
    onUpdateStudent: (student: Student, name: String, nis: String, className: String) -> Unit,
    onDeleteStudent: (Student) -> Unit,
    onDeleteStudentsBatch: (Set<String>) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var showManualDialog by remember { mutableStateOf(false) }
    var editingStudent by remember { mutableStateOf<Student?>(null) }
    var deletingStudent by remember { mutableStateOf<Student?>(null) }
    var viewingStudent by remember { mutableStateOf<Student?>(null) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedStudentIds by remember { mutableStateOf(setOf<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    var showBulkImportSheet by remember { mutableStateOf(false) }
    var bulkImportTitle by remember { mutableStateOf("Salin-Tempel (Copas) Daftar Siswa") }
    var bulkImportText by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            readTextFromUri(context, uri)
                .onSuccess { content ->
                    bulkImportTitle = "Pratinjau Upload File Siswa"
                    bulkImportText = content
                    showBulkImportSheet = true
                }
                .onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Gagal membaca file.")
                }
        }
    }

    val recapByStudentId = remember(recaps) { recaps.associateBy { it.student.id } }

    val filteredStudents = remember(snapshot.students, selectedClass, searchQuery) {
        snapshot.students.filter { st ->
            val classMatch = selectedClass == GradebookViewModel.ALL_CLASSES ||
                st.className.equals(selectedClass, ignoreCase = true)
            val queryMatch = searchQuery.isBlank() ||
                st.name.contains(searchQuery, ignoreCase = true) ||
                st.nis.contains(searchQuery, ignoreCase = true) ||
                st.className.contains(searchQuery, ignoreCase = true)
            classMatch && queryMatch
        }
    }

    val defaultClassSuggestion = remember(selectedClass, snapshot.availableClasses) {
        if (selectedClass != GradebookViewModel.ALL_CLASSES) selectedClass
        else snapshot.availableClasses.firstOrNull() ?: "X IPA 1"
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = filteredStudents.size,
        resetKey = selectedClass to searchQuery
    )
    val pagedStudents = pagination.slice(filteredStudents)
    val pageStartIndex = pagination.startIndex(filteredStudents.size)

    val filteredIds = remember(filteredStudents) { filteredStudents.map { it.id }.toSet() }
    val pageIds = remember(pagedStudents) { pagedStudents.map { it.id }.toSet() }

    LaunchedEffect(filteredIds) {
        selectedStudentIds = selectedStudentIds.intersect(filteredIds)
        if (filteredIds.isEmpty()) selectionMode = false
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header + 3-way input strip + neat filter row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Daftar Siswa",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    Text(
                        text = if (selectedClass == GradebookViewModel.ALL_CLASSES) {
                            "(${snapshot.students.size} siswa terdaftar)"
                        } else {
                            "(${filteredStudents.size} siswa • ${snapshot.students.size} terdaftar)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            ThreeWayInputStrip(
                manualLabel = "Manual",
                pasteLabel = "Copas",
                uploadLabel = "Upload",
                onManualClick = {
                    editingStudent = null
                    showManualDialog = true
                },
                onPasteClick = {
                    bulkImportTitle = "Salin-Tempel (Copas) Daftar Siswa"
                    bulkImportText = ""
                    showBulkImportSheet = true
                },
                onUploadClick = {
                    filePickerLauncher.launch(
                        arrayOf("text/csv", "text/plain", "text/comma-separated-values", "application/csv", "*/*")
                    )
                },
                tagPrefix = "student"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchIconToggleButton(
                    expanded = isSearchExpanded,
                    hasActiveQuery = searchQuery.isNotBlank(),
                    onToggle = { isSearchExpanded = !isSearchExpanded },
                    testTag = "student_search_toggle"
                )
                if (snapshot.availableClasses.isNotEmpty()) {
                    ClassFilterDropdown(
                        availableClasses = snapshot.availableClasses,
                        selectedClass = selectedClass,
                        onSelectClass = onSelectClass,
                        compact = true,
                        testTag = "students_class_filter_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (filteredStudents.isNotEmpty()) {
                    SelectionModeToggleButton(
                        isSelectionMode = selectionMode,
                        onToggle = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedStudentIds = emptySet()
                        },
                        testTag = "students_selection_toggle"
                    )
                }
            }

            ExpandableSearchField(
                expanded = isSearchExpanded,
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onCollapse = { isSearchExpanded = false },
                placeholder = "Cari nama, NIS, atau kelas...",
                testTag = "student_search_input"
            )

            BulkSelectionActionBar(
                visible = selectionMode && filteredStudents.isNotEmpty(),
                selectedCount = selectedStudentIds.size,
                pageSelectableIds = pageIds,
                allSelectableIds = filteredIds,
                selectedIds = selectedStudentIds,
                itemLabel = "siswa",
                onToggleSelectPage = {
                    val allPageSelected = pageIds.isNotEmpty() && pageIds.all { it in selectedStudentIds }
                    selectedStudentIds = if (allPageSelected) {
                        selectedStudentIds - pageIds
                    } else {
                        selectedStudentIds + pageIds
                    }
                },
                onToggleSelectAll = {
                    val allSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedStudentIds }
                    selectedStudentIds = if (allSelected) emptySet() else filteredIds
                },
                onDeleteSelected = {
                    if (selectedStudentIds.isNotEmpty()) showBulkDeleteConfirm = true
                },
                onExitSelectionMode = {
                    selectionMode = false
                    selectedStudentIds = emptySet()
                },
                testTagPrefix = "students"
            )
        }

        if (filteredStudents.isEmpty()) {
            EmptyStateIllustrationCard(
                title = if (snapshot.students.isEmpty()) "Belum Ada Data Siswa" else "Siswa Tidak Ditemukan",
                subtitle = "Tambahkan siswa secara manual, salin-tempel (copas) langsung dari Excel/WhatsApp, atau unggah file CSV/TXT.",
                primaryActionLabel = "Tambah Siswa Manual",
                onPrimaryAction = {
                    editingStudent = null
                    showManualDialog = true
                },
                secondaryActionLabel = "Copas Daftar Siswa",
                onSecondaryAction = {
                    bulkImportTitle = "Salin-Tempel (Copas) Daftar Siswa"
                    bulkImportText = ""
                    showBulkImportSheet = true
                },
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "students_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredStudents.size,
                        itemLabel = "siswa",
                        testTagPrefix = "students_top"
                    )
                }
                itemsIndexed(pagedStudents, key = { _, st -> st.id }) { index, student ->
                    val globalNumber = pageStartIndex + index + 1
                    val recap = recapByStudentId[student.id]
                    val isSelected = student.id in selectedStudentIds
                    Surface(
                        shape = RoundedCornerShape(16.dp),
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
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (selectionMode) {
                                    selectedStudentIds = if (isSelected) {
                                        selectedStudentIds - student.id
                                    } else {
                                        selectedStudentIds + student.id
                                    }
                                } else {
                                    viewingStudent = student
                                }
                            }
                            .testTag("student_card_${student.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (selectionMode) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        selectedStudentIds = if (checked) {
                                            selectedStudentIds + student.id
                                        } else {
                                            selectedStudentIds - student.id
                                        }
                                    },
                                    modifier = Modifier.testTag("student_checkbox_${student.id}")
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = String.format("%02d", globalNumber),
                                    style = MonoScoreSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = student.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = student.className,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (student.nis.isNotBlank()) {
                                        Text(
                                            text = "NIS ${student.nis}",
                                            style = MonoScoreSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            ScoreBadge(
                                score = recap?.finalScore,
                                kkm = kkmThreshold,
                                showPredicate = true
                            )

                            if (!selectionMode) {
                                IconButton(
                                    onClick = {
                                        editingStudent = student
                                        showManualDialog = true
                                    },
                                    modifier = Modifier.testTag("edit_student_${student.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = stringResource(R.string.cd_edit_item),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { deletingStudent = student },
                                    modifier = Modifier.testTag("delete_student_${student.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = stringResource(R.string.cd_delete_item),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "students_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredStudents.size,
                        itemLabel = "siswa",
                        testTagPrefix = "students_bottom",
                        onPageChanged = {
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Manual Add / Edit Student Dialog
    if (showManualDialog) {
        StudentManualDialog(
            initialStudent = editingStudent,
            defaultClassName = defaultClassSuggestion,
            onDismiss = { showManualDialog = false },
            onSave = { name, nis, className ->
                val target = editingStudent
                if (target == null) {
                    onAddStudent(name, nis, className)
                } else {
                    onUpdateStudent(target, name, nis, className)
                }
                showManualDialog = false
            }
        )
    }

    // Bulk Paste / File Upload Import Bottom Sheet
    if (showBulkImportSheet) {
        StudentBulkImportSheet(
            title = bulkImportTitle,
            initialText = bulkImportText,
            defaultClassName = defaultClassSuggestion,
            onDismiss = { showBulkImportSheet = false },
            onImport = { parsedRows ->
                onImportStudents(parsedRows)
                showBulkImportSheet = false
            }
        )
    }

    // Delete confirmation
    deletingStudent?.let { student ->
        AlertDialog(
            onDismissRequest = { deletingStudent = null },
            title = { Text("Hapus Siswa?") },
            text = { Text("Menghapus \"${student.name}\" juga akan menghapus seluruh catatan nilai siswa tersebut.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStudent(student)
                        deletingStudent = null
                    },
                    modifier = Modifier.testTag("confirm_delete_student")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingStudent = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // Bulk delete confirmation
    if (showBulkDeleteConfirm && selectedStudentIds.isNotEmpty()) {
        val count = selectedStudentIds.size
        BulkDeleteConfirmDialog(
            title = "Hapus $count Siswa Terpilih?",
            message = "Sebanyak $count siswa yang dipilih beserta seluruh catatan nilai mereka akan dihapus permanen. Tindakan ini tidak dapat dibatalkan.",
            confirmLabel = "Hapus ($count)",
            onConfirm = {
                onDeleteStudentsBatch(selectedStudentIds)
                selectedStudentIds = emptySet()
                selectionMode = false
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false },
            confirmTestTag = "confirm_bulk_delete_students"
        )
    }

    // Student Grade Detail Bottom Sheet
    viewingStudent?.let { student ->
        ModalBottomSheet(
            onDismissRequest = { viewingStudent = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            val recap = recapByStudentId[student.id]
            val applicable = snapshot.assessments.filter {
                it.className.isBlank() || it.className.equals(student.className, ignoreCase = true)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(student.name, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = buildString {
                                append(student.className)
                                if (student.nis.isNotBlank()) append(" • NIS ${student.nis}")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ScoreBadge(score = recap?.finalScore, kkm = kkmThreshold, showPredicate = true)
                }

                HorizontalDivider()

                if (applicable.isEmpty()) {
                    Text(
                        text = "Belum ada item penilaian untuk siswa ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    applicable.forEach { assessment ->
                        val grade = snapshot.gradesByKey["${assessment.id}_${student.id}"]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CategoryPill(assessment.categoryEnum)
                                    Text(
                                        text = assessment.displayTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (grade != null) {
                                        ScoreConverter.formatRawDisplay(
                                            assessment.scaleTypeEnum,
                                            grade.rawValue,
                                            grade.normalizedScore,
                                            assessment.criteriaLabels.size
                                        )
                                    } else {
                                        "Belum dinilai"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!grade?.notes.isNullOrBlank()) {
                                    Text(
                                        text = "Catatan: ${grade?.notes}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                            ScoreBadge(score = grade?.normalizedScore, kkm = assessment.kkm)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun StudentManualDialog(
    initialStudent: Student?,
    defaultClassName: String,
    onDismiss: () -> Unit,
    onSave: (name: String, nis: String, className: String) -> Unit
) {
    var name by remember { mutableStateOf(initialStudent?.name ?: "") }
    var nis by remember { mutableStateOf(initialStudent?.nis ?: "") }
    var className by remember { mutableStateOf(initialStudent?.className ?: defaultClassName) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialStudent == null) "Tambah Siswa Manual" else "Ubah Data Siswa") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(100)
                        showError = false
                    },
                    label = { Text("Nama Lengkap Siswa *") },
                    isError = showError && name.isBlank(),
                    supportingText = if (showError && name.isBlank()) {
                        { Text("Nama wajib diisi") }
                    } else null,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_name_input")
                )
                OutlinedTextField(
                    value = nis,
                    onValueChange = { nis = it.take(40) },
                    label = { Text("NIS / No. Absen (Opsional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_nis_input")
                )
                OutlinedTextField(
                    value = className,
                    onValueChange = { className = it.take(50) },
                    label = { Text("Kelas *") },
                    placeholder = { Text("Contoh: X IPA 1") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("student_class_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        showError = true
                    } else {
                        onSave(name.trim(), nis.trim(), className.trim().ifBlank { "Kelas A" })
                    }
                },
                modifier = Modifier.testTag("student_save_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentBulkImportSheet(
    title: String,
    initialText: String,
    defaultClassName: String,
    onDismiss: () -> Unit,
    onImport: (List<ParsedStudentRow>) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var rawText by remember(initialText) { mutableStateOf(initialText) }
    var defaultClass by remember(defaultClassName) { mutableStateOf(defaultClassName) }
    val parsedRows = remember(rawText, defaultClass) {
        ImportExportParsers.parseStudents(rawText, defaultClass)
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
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Format fleksibel: 1 nama per baris, atau pisahkan kolom dengan koma/tab (contoh: 202401, Ahmad Fauzi, X IPA 1). Nomor urut otomatis dibersihkan.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = defaultClass,
                onValueChange = { defaultClass = it.take(50) },
                label = { Text("Kelas Default (jika tidak ada kolom kelas)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bulk_student_class_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) rawText = pasted
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("bulk_student_clipboard_button")
                ) {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tempel Clipboard")
                }
                TextButton(
                    onClick = {
                        rawText = "1. Ahmad Fauzi\n2. Budi Santoso\n3. Citra Lestari\n4. Dewi Anggraini\n5. Eka Pratama"
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Contoh Teks")
                }
            }

            OutlinedTextField(
                value = rawText,
                onValueChange = { rawText = it },
                label = { Text("Tempel Daftar Siswa di Sini") },
                placeholder = { Text("2024001, Ahmad Fauzi, X IPA 1\n2024002, Siti Nurhaliza, X IPA 1") },
                minLines = 5,
                maxLines = 9,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bulk_student_text_input")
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
                        text = "Pratinjau: ${parsedRows.size} siswa terbaca",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (parsedRows.isEmpty()) {
                        Text(
                            text = "Belum ada baris valid yang terdeteksi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        parsedRows.take(5).forEachIndexed { idx, row ->
                            Text(
                                text = "${idx + 1}. ${row.name}" +
                                    (if (row.nis.isNotBlank()) " (${row.nis})" else "") +
                                    " — ${row.className}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (parsedRows.size > 5) {
                            Text(
                                text = "...dan ${parsedRows.size - 5} siswa lainnya",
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
                    onClick = { onImport(parsedRows) },
                    enabled = parsedRows.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("bulk_student_confirm_button")
                ) {
                    Text("Impor ${parsedRows.size} Siswa")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
