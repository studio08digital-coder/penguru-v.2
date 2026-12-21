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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AttendanceStatus
import com.example.data.JournalAttendanceSummary
import com.example.data.JournalPdfGenerator
import com.example.data.JournalPhotoCodec
import com.example.data.JournalPrefillDraft
import com.example.data.PdfPaperSize
import com.example.data.TeacherJournal
import com.example.ui.GradebookSnapshot
import com.example.ui.GradebookViewModel
import com.example.ui.components.BulkDeleteConfirmDialog
import com.example.ui.components.BulkSelectionActionBar
import com.example.ui.components.ClassFilterDropdown
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.ExpandableSearchField
import com.example.ui.components.FilterDropdown
import com.example.ui.components.SearchIconToggleButton
import com.example.ui.components.SelectionModeToggleButton
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.MonoScoreSmall
import kotlinx.coroutines.launch

private enum class JournalSort(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama"),
    CLASS_ASC("Kelas A–Z")
}

@Composable
fun JournalScreen(
    teacherName: String,
    snapshot: GradebookSnapshot,
    selectedClass: String,
    onSelectClass: (String) -> Unit,
    onCreateJournal: (
        dateMillis: Long,
        className: String,
        lessonHour: String,
        material: String,
        activity: String,
        activityPhotos: List<String>,
        notes: String,
        notesPhotos: List<String>
    ) -> Unit,
    onUpdateJournal: (
        journal: TeacherJournal,
        dateMillis: Long,
        className: String,
        lessonHour: String,
        material: String,
        activity: String,
        activityPhotos: List<String>,
        notes: String,
        notesPhotos: List<String>
    ) -> Unit,
    onDeleteJournal: (TeacherJournal) -> Unit,
    onDeleteJournalsBatch: (Set<String>) -> Unit,
    onOpenAttendanceForJournal: (dateMillis: Long, className: String) -> Unit,
    pendingPrefill: JournalPrefillDraft? = null,
    onConsumePrefill: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(JournalSort.NEWEST) }
    var showFormSheet by remember { mutableStateOf(false) }
    var editingJournal by remember { mutableStateOf<TeacherJournal?>(null) }
    var activePrefill by remember { mutableStateOf<JournalPrefillDraft?>(null) }
    var viewingJournal by remember { mutableStateOf<TeacherJournal?>(null) }
    var deletingJournal by remember { mutableStateOf<TeacherJournal?>(null) }
    var lightboxPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(pendingPrefill) {
        if (pendingPrefill != null) {
            editingJournal = null
            activePrefill = pendingPrefill
            showFormSheet = true
            onConsumePrefill()
        }
    }

    // Pair of (journals to export, label for header/file)
    var pdfExportTarget by remember { mutableStateOf<Pair<List<TeacherJournal>, String>?>(null) }
    var pendingSavePaper by remember { mutableStateOf<PdfPaperSize?>(null) }
    var isExportingPdf by remember { mutableStateOf(false) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedJournalIds by remember { mutableStateOf(setOf<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val knownClasses = snapshot.allKnownClasses

    val filteredJournals = remember(snapshot.journals, selectedClass, searchQuery, sortMode) {
        val filtered = snapshot.journals.filter { j ->
            val classMatch = selectedClass == GradebookViewModel.ALL_CLASSES ||
                j.className.equals(selectedClass, ignoreCase = true)
            val queryMatch = searchQuery.isBlank() ||
                j.material.contains(searchQuery, ignoreCase = true) ||
                j.activity.contains(searchQuery, ignoreCase = true) ||
                j.notes.contains(searchQuery, ignoreCase = true) ||
                j.className.contains(searchQuery, ignoreCase = true) ||
                j.lessonHour.contains(searchQuery, ignoreCase = true)
            classMatch && queryMatch
        }
        when (sortMode) {
            JournalSort.NEWEST -> filtered.sortedByDescending { it.dateMillis }
            JournalSort.OLDEST -> filtered.sortedBy { it.dateMillis }
            JournalSort.CLASS_ASC -> filtered.sortedWith(
                compareBy<TeacherJournal> { it.className.lowercase() }.thenByDescending { it.dateMillis }
            )
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = filteredJournals.size,
        resetKey = Triple(selectedClass, searchQuery, sortMode)
    )
    val pagedJournals = pagination.slice(filteredJournals)

    val filteredIds = remember(filteredJournals) { filteredJournals.map { it.id }.toSet() }
    val pageIds = remember(pagedJournals) { pagedJournals.map { it.id }.toSet() }

    LaunchedEffect(filteredIds) {
        selectedJournalIds = selectedJournalIds.intersect(filteredIds)
        if (filteredIds.isEmpty()) selectionMode = false
    }

    val defaultClassSuggestion = remember(selectedClass, knownClasses) {
        if (selectedClass != GradebookViewModel.ALL_CLASSES) selectedClass
        else knownClasses.firstOrNull() ?: "X IPA 1"
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val target = pdfExportTarget
        val paper = pendingSavePaper
        if (uri != null && target != null && paper != null) {
            scope.launch {
                isExportingPdf = true
                JournalPdfGenerator.writePdfToUri(
                    context = context,
                    uri = uri,
                    teacherName = teacherName,
                    classFilterLabel = target.second,
                    journals = target.first,
                    snapshot = snapshot,
                    paperSize = paper
                ).onSuccess {
                    onShowMessage("PDF Jurnal (${paper.shortLabel}) berhasil disimpan")
                    pdfExportTarget = null
                }.onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Gagal menyimpan file PDF")
                }
                isExportingPdf = false
                pendingSavePaper = null
            }
        } else {
            pendingSavePaper = null
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header + Search + Neat Dropdown Filters + Selection Mode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Jurnal Guru",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${filteredJournals.size} catatan mengajar tercatat",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (filteredJournals.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = {
                            pdfExportTarget = filteredJournals to selectedClass
                        },
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("journal_print_pdf_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF", maxLines = 1)
                    }
                }
                Button(
                    onClick = {
                        editingJournal = null
                        activePrefill = null
                        showFormSheet = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("create_journal_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tulis", maxLines = 1)
                }
            }

            // Holiday notice banner if today is configured as a holiday
            val todayHolidayMatch = remember(snapshot.holidayConfig) {
                snapshot.holidayConfig.matchForDate(System.currentTimeMillis())
            }
            if (todayHolidayMatch != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_today_holiday_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EventBusy,
                            contentDescription = "Informasi hari libur",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "Hari Ini Libur • ${todayHolidayMatch.primaryTitle}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${todayHolidayMatch.detailLine}. Jurnal tetap dapat ditulis untuk kegiatan khusus (mis. upacara).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        TextButton(
                            onClick = {
                                editingJournal = null
                                activePrefill = JournalPrefillDraft(
                                    dateMillis = System.currentTimeMillis(),
                                    className = defaultClassSuggestion,
                                    lessonHour = "1",
                                    materialHint = todayHolidayMatch.suggestedJournalTitle ?: todayHolidayMatch.primaryTitle
                                )
                                showFormSheet = true
                            },
                            modifier = Modifier.testTag("journal_write_holiday_button")
                        ) {
                            Text("Catat", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Live reminder banner for today's scheduled classes that don't have a journal yet
            val pendingToday = remember(snapshot.schedules, snapshot.journals) {
                snapshot.pendingSchedulesToday()
            }
            if (pendingToday.isNotEmpty()) {
                val firstPending = pendingToday.first()
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_today_reminder_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pengingat Jadwal Hari Ini (${pendingToday.size} belum diisi)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val clockRange = firstPending.clockRangeText(snapshot.bellSchedule)
                            Text(
                                text = buildString {
                                    append("${firstPending.className} • Jam ke-${firstPending.formattedPeriodLabel}")
                                    if (clockRange.isNotBlank()) {
                                        append(" ($clockRange)")
                                    } else {
                                        append(" (${firstPending.formattedReminderTime})")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                editingJournal = null
                                activePrefill = JournalPrefillDraft(
                                    dateMillis = System.currentTimeMillis(),
                                    className = firstPending.className,
                                    lessonHour = firstPending.lessonHour,
                                    materialHint = firstPending.subject
                                )
                                showFormSheet = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("journal_today_reminder_fill_button")
                        ) {
                            Text("Isi", maxLines = 1)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchIconToggleButton(
                    expanded = isSearchExpanded,
                    hasActiveQuery = searchQuery.isNotBlank(),
                    onToggle = { isSearchExpanded = !isSearchExpanded },
                    testTag = "journal_search_toggle"
                )
                if (knownClasses.isNotEmpty()) {
                    ClassFilterDropdown(
                        availableClasses = knownClasses,
                        selectedClass = selectedClass,
                        onSelectClass = onSelectClass,
                        compact = true,
                        testTag = "journal_class_filter_dropdown",
                        modifier = Modifier.weight(1.05f)
                    )
                }
                FilterDropdown(
                    label = "Urutkan",
                    options = JournalSort.entries,
                    selectedOption = sortMode,
                    optionLabel = { it.label },
                    onOptionSelected = { sortMode = it },
                    leadingIcon = Icons.Filled.SwapVert,
                    compact = true,
                    testTag = "journal_sort_dropdown",
                    modifier = Modifier.weight(1f)
                )
                if (filteredJournals.isNotEmpty()) {
                    SelectionModeToggleButton(
                        isSelectionMode = selectionMode,
                        compactIconOnly = knownClasses.isNotEmpty(),
                        onToggle = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedJournalIds = emptySet()
                        },
                        testTag = "journal_selection_toggle"
                    )
                }
            }

            ExpandableSearchField(
                expanded = isSearchExpanded,
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onCollapse = { isSearchExpanded = false },
                placeholder = "Cari materi, kegiatan, catatan, atau kelas...",
                testTag = "journal_search_input"
            )

            BulkSelectionActionBar(
                visible = selectionMode && filteredJournals.isNotEmpty(),
                selectedCount = selectedJournalIds.size,
                pageSelectableIds = pageIds,
                allSelectableIds = filteredIds,
                selectedIds = selectedJournalIds,
                itemLabel = "jurnal",
                onToggleSelectPage = {
                    val allPageSelected = pageIds.isNotEmpty() && pageIds.all { it in selectedJournalIds }
                    selectedJournalIds = if (allPageSelected) {
                        selectedJournalIds - pageIds
                    } else {
                        selectedJournalIds + pageIds
                    }
                },
                onToggleSelectAll = {
                    val allSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedJournalIds }
                    selectedJournalIds = if (allSelected) emptySet() else filteredIds
                },
                onDeleteSelected = {
                    if (selectedJournalIds.isNotEmpty()) showBulkDeleteConfirm = true
                },
                onExitSelectionMode = {
                    selectionMode = false
                    selectedJournalIds = emptySet()
                },
                testTagPrefix = "journal"
            )
        }

        if (filteredJournals.isEmpty()) {
            EmptyStateIllustrationCard(
                title = if (snapshot.journals.isEmpty()) "Belum Ada Jurnal Guru" else "Jurnal Tidak Ditemukan",
                subtitle = if (snapshot.journals.isEmpty()) {
                    "Catat aktivitas mengajar harian lengkap dengan hari/tanggal, kelas, jam ke-, materi, kegiatan, catatan, serta lampiran foto."
                } else {
                    "Coba ubah kata kunci pencarian atau filter kelas yang dipilih."
                },
                primaryActionLabel = if (snapshot.journals.isEmpty()) "Isi Jurnal Pertama" else "Reset Pencarian",
                onPrimaryAction = {
                    if (snapshot.journals.isEmpty()) {
                        editingJournal = null
                        showFormSheet = true
                    } else {
                        searchQuery = ""
                        onSelectClass(GradebookViewModel.ALL_CLASSES)
                    }
                },
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "journal_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredJournals.size,
                        itemLabel = "jurnal",
                        testTagPrefix = "journal_top"
                    )
                }

                items(pagedJournals, key = { it.id }) { journal ->
                    val isSelected = journal.id in selectedJournalIds
                    val attendanceSummary = snapshot.attendanceSummaryFor(journal.dateMillis, journal.className)
                    JournalListCard(
                        journal = journal,
                        attendanceSummary = attendanceSummary,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        onCardClick = {
                            if (selectionMode) {
                                selectedJournalIds = if (isSelected) {
                                    selectedJournalIds - journal.id
                                } else {
                                    selectedJournalIds + journal.id
                                }
                            } else {
                                viewingJournal = journal
                            }
                        },
                        onToggleSelect = { checked ->
                            selectedJournalIds = if (checked) {
                                selectedJournalIds + journal.id
                            } else {
                                selectedJournalIds - journal.id
                            }
                        },
                        onEdit = {
                            editingJournal = journal
                            showFormSheet = true
                        },
                        onDelete = { deletingJournal = journal },
                        onOpenAttendance = {
                            onOpenAttendanceForJournal(journal.dateMillis, journal.className)
                        },
                        onPhotoClick = { caption, base64 -> lightboxPhoto = caption to base64 }
                    )
                }

                item(key = "journal_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredJournals.size,
                        itemLabel = "jurnal",
                        testTagPrefix = "journal_bottom",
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
        JournalFormSheet(
            snapshot = snapshot,
            initialJournal = editingJournal,
            availableClasses = knownClasses,
            defaultClassName = defaultClassSuggestion,
            prefillDraft = activePrefill,
            onDismiss = {
                showFormSheet = false
                activePrefill = null
            },
            onShowMessage = onShowMessage,
            onSave = { dateMillis, className, lessonHour, material, activity, actPhotos, notes, notePhotos ->
                val target = editingJournal
                if (target == null) {
                    onCreateJournal(
                        dateMillis,
                        className,
                        lessonHour,
                        material,
                        activity,
                        actPhotos,
                        notes,
                        notePhotos
                    )
                } else {
                    onUpdateJournal(
                        target,
                        dateMillis,
                        className,
                        lessonHour,
                        material,
                        activity,
                        actPhotos,
                        notes,
                        notePhotos
                    )
                }
                showFormSheet = false
                activePrefill = null
            }
        )
    }

    viewingJournal?.let { journal ->
        val summary = snapshot.attendanceSummaryFor(journal.dateMillis, journal.className)
        JournalDetailSheet(
            journal = journal,
            attendanceSummary = summary,
            onDismiss = { viewingJournal = null },
            onEdit = {
                viewingJournal = null
                editingJournal = journal
                showFormSheet = true
            },
            onDelete = {
                viewingJournal = null
                deletingJournal = journal
            },
            onOpenAttendance = {
                viewingJournal = null
                onOpenAttendanceForJournal(journal.dateMillis, journal.className)
            },
            onPrintPdf = {
                viewingJournal = null
                pdfExportTarget = listOf(journal) to journal.className
            }
        )
    }

    pdfExportTarget?.let { (targetJournals, scopeLabel) ->
        JournalPdfExportDialog(
            journalCount = targetJournals.size,
            scopeLabel = scopeLabel,
            isExporting = isExportingPdf,
            onDismiss = { pdfExportTarget = null },
            onPrint = { paper ->
                JournalPdfGenerator.printJournalPdf(
                    context = context,
                    jobName = "Jurnal Guru ($scopeLabel - ${paper.shortLabel})",
                    teacherName = teacherName,
                    classFilterLabel = scopeLabel,
                    journals = targetJournals,
                    snapshot = snapshot,
                    paperSize = paper
                ).onSuccess {
                    pdfExportTarget = null
                }.onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Gagal membuka dialog cetak Android")
                }
            },
            onSavePdf = { paper ->
                pendingSavePaper = paper
                createPdfLauncher.launch(
                    JournalPdfGenerator.suggestedFileName(scopeLabel, paper)
                )
            }
        )
    }

    deletingJournal?.let { journal ->
        AlertDialog(
            onDismissRequest = { deletingJournal = null },
            title = { Text("Hapus Jurnal?") },
            text = {
                Text("Jurnal \"${journal.material}\" (${journal.className}, ${JournalPhotoCodec.formatFullDate(journal.dateMillis)}) akan dihapus permanen.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteJournal(journal)
                        deletingJournal = null
                    },
                    modifier = Modifier.testTag("confirm_delete_journal")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingJournal = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showBulkDeleteConfirm && selectedJournalIds.isNotEmpty()) {
        val count = selectedJournalIds.size
        BulkDeleteConfirmDialog(
            title = "Hapus $count Jurnal Terpilih?",
            message = "Sebanyak $count entri jurnal guru beserta lampiran fotonya akan dihapus permanen. Tindakan ini tidak dapat dibatalkan.",
            confirmLabel = "Hapus ($count)",
            onConfirm = {
                onDeleteJournalsBatch(selectedJournalIds)
                selectedJournalIds = emptySet()
                selectionMode = false
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false },
            confirmTestTag = "confirm_bulk_delete_journals"
        )
    }

    lightboxPhoto?.let { (caption, base64) ->
        JournalPhotoLightboxDialog(
            caption = caption,
            base64Photo = base64,
            onDismiss = { lightboxPhoto = null }
        )
    }
}

@Composable
private fun JournalListCard(
    journal: TeacherJournal,
    attendanceSummary: JournalAttendanceSummary,
    selectionMode: Boolean,
    isSelected: Boolean,
    onCardClick: () -> Unit,
    onToggleSelect: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenAttendance: () -> Unit,
    onPhotoClick: (caption: String, base64: String) -> Unit
) {
    val allPhotos = remember(journal.activityPhotos, journal.notesPhotos) {
        journal.activityPhotos.mapIndexed { idx, p -> "Foto Kegiatan (${idx + 1})" to p } +
            journal.notesPhotos.mapIndexed { idx, p -> "Foto Catatan (${idx + 1})" to p }
    }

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
            .clickable(onClick = onCardClick)
            .testTag("journal_card_${journal.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = onToggleSelect,
                            modifier = Modifier.testTag("journal_checkbox_${journal.id}")
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = journal.className,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Jam ${journal.lessonHour}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (journal.totalPhotoCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = journal.totalPhotoCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                if (!selectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_journal_${journal.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.cd_edit_item),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_journal_${journal.id}")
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

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = JournalPhotoCodec.formatFullDate(journal.dateMillis),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = journal.material,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (journal.activity.isNotBlank()) {
                Text(
                    text = "Kegiatan: ${journal.activity}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (journal.notes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Catatan: ${journal.notes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Synced attendance summary strip inside Journal card
            if (attendanceSummary.hasData) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !selectionMode, onClick = onOpenAttendance)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FactCheck,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Absensi Tersinkron",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Text(
                                text = "${attendanceSummary.recordedCount}/${attendanceSummary.totalStudents} siswa",
                                style = MonoScoreSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val pairs = listOf(
                                AttendanceStatus.HADIR to attendanceSummary.hadirCount,
                                AttendanceStatus.TERLAMBAT to attendanceSummary.terlambatCount,
                                AttendanceStatus.IZIN to attendanceSummary.izinCount,
                                AttendanceStatus.SAKIT to attendanceSummary.sakitCount,
                                AttendanceStatus.ALPHA to attendanceSummary.alphaCount
                            )
                            pairs.forEach { (st, count) ->
                                val colors = attendanceColorsFor(st)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = colors.container,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "${st.shortCode}:$count",
                                        style = MonoScoreSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.onContainer,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (allPhotos.isNotEmpty() && !selectionMode) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(allPhotos) { _, (caption, base64) ->
                        JournalReadOnlyPhotoThumb(
                            base64Photo = base64,
                            contentDescription = caption,
                            sizeDp = 68,
                            onClick = { onPhotoClick(caption, base64) }
                        )
                    }
                }
            }
        }
    }
}
