package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.GradebookRepository
import com.example.data.JournalPhotoCodec
import com.example.data.ScheduleDay
import com.example.data.Student
import com.example.ui.GradebookSnapshot
import com.example.ui.GradebookViewModel
import com.example.ui.components.BulkDeleteConfirmDialog
import com.example.ui.components.BulkSelectionActionBar
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.ExpandableSearchField
import com.example.ui.components.FilterDropdown
import com.example.ui.components.SearchIconToggleButton
import com.example.ui.components.SelectionModeToggleButton
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.AttendanceSickActiveDark
import com.example.ui.theme.AttendanceSickActiveLight
import com.example.ui.theme.AttendanceSickBgDark
import com.example.ui.theme.AttendanceSickBgLight
import com.example.ui.theme.AttendanceSickFgDark
import com.example.ui.theme.AttendanceSickFgLight
import com.example.ui.theme.MonoScoreSmall
import kotlinx.coroutines.launch

private const val ATTENDANCE_SCHEDULED_DAY_FILTER = "__SCHEDULED_DAY__"

private enum class AttendanceSubTab(val label: String, val testTag: String) {
    INPUT("Input", "attendance_tab_input"),
    REKAP("Rekap", "attendance_tab_recap")
}

private enum class AttendanceFilterOption(val label: String) {
    ALL("Semua Status"),
    HADIR("Hadir"),
    TERLAMBAT("Terlambat"),
    IZIN("Izin"),
    SAKIT("Sakit"),
    ALPHA("Alpha"),
    UNMARKED("Belum Diabsen")
}

internal data class AttendanceVisualColors(
    val container: Color,
    val onContainer: Color,
    val activeBg: Color,
    val onActiveBg: Color
)

@Composable
internal fun attendanceColorsFor(status: AttendanceStatus): AttendanceVisualColors {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    return when (status) {
        AttendanceStatus.HADIR -> AttendanceVisualColors(
            container = scheme.secondaryContainer,
            onContainer = scheme.onSecondaryContainer,
            activeBg = scheme.secondary,
            onActiveBg = scheme.onSecondary
        )
        AttendanceStatus.TERLAMBAT -> AttendanceVisualColors(
            container = scheme.tertiaryContainer,
            onContainer = scheme.onTertiaryContainer,
            activeBg = scheme.tertiary,
            onActiveBg = scheme.onTertiary
        )
        AttendanceStatus.IZIN -> AttendanceVisualColors(
            container = scheme.primaryContainer,
            onContainer = scheme.onPrimaryContainer,
            activeBg = scheme.primary,
            onActiveBg = scheme.onPrimary
        )
        AttendanceStatus.SAKIT -> if (isDark) {
            AttendanceVisualColors(
                container = AttendanceSickBgDark,
                onContainer = AttendanceSickFgDark,
                activeBg = AttendanceSickActiveDark,
                onActiveBg = AttendanceSickBgDark
            )
        } else {
            AttendanceVisualColors(
                container = AttendanceSickBgLight,
                onContainer = AttendanceSickFgLight,
                activeBg = AttendanceSickActiveLight,
                onActiveBg = Color.White
            )
        }
        AttendanceStatus.ALPHA -> AttendanceVisualColors(
            container = scheme.errorContainer,
            onContainer = scheme.onErrorContainer,
            activeBg = scheme.error,
            onActiveBg = scheme.onError
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttendanceScreen(
    snapshot: GradebookSnapshot,
    selectedClass: String,
    selectedDateMillis: Long,
    pendingClassOverride: String? = null,
    onConsumeClassOverride: () -> Unit = {},
    onSelectDateMillis: (Long) -> Unit,
    onSelectClass: (String) -> Unit,
    onSaveAttendance: (
        dateMillis: Long,
        student: Student,
        status: AttendanceStatus,
        notes: String,
        existsInStore: Boolean
    ) -> Unit,
    onMarkAllAttendance: (
        dateMillis: Long,
        students: List<Student>,
        status: AttendanceStatus,
        existingAttendanceIds: Set<String>
    ) -> Unit,
    onDeleteAttendanceBatch: (dateMillis: Long, studentIds: Set<String>) -> Unit,
    onNavigateToStudents: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSubTab by rememberSaveable { mutableStateOf(AttendanceSubTab.INPUT) }

    val dateKey = remember(selectedDateMillis) { JournalPhotoCodec.toDateKey(selectedDateMillis) }
    val todayKey = remember { JournalPhotoCodec.toDateKey(System.currentTimeMillis()) }
    val isToday = dateKey == todayKey

    val selectedDay = remember(selectedDateMillis) { ScheduleDay.fromDateMillis(selectedDateMillis) }
    val daySchedules = remember(snapshot.schedules, selectedDateMillis) {
        snapshot.schedulesForDate(selectedDateMillis)
    }
    val scheduledClassesForDay = remember(daySchedules) {
        daySchedules.map { it.className.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val hasAnySchedules = snapshot.schedules.isNotEmpty()

    var activeClassFilter by remember {
        mutableStateOf(
            when {
                !pendingClassOverride.isNullOrBlank() -> pendingClassOverride
                hasAnySchedules -> ATTENDANCE_SCHEDULED_DAY_FILTER
                else -> selectedClass
            }
        )
    }
    var lastObservedDateKey by remember { mutableStateOf(dateKey) }

    // Sync filter automatically when switching date (e.g. Selasa -> show classes taught on Selasa)
    // or when navigated explicitly from a specific journal card.
    LaunchedEffect(dateKey, pendingClassOverride, hasAnySchedules, selectedClass) {
        val dateChanged = dateKey != lastObservedDateKey
        if (!pendingClassOverride.isNullOrBlank()) {
            activeSubTab = AttendanceSubTab.INPUT
            activeClassFilter = pendingClassOverride
            onConsumeClassOverride()
        } else if (dateChanged && hasAnySchedules) {
            activeClassFilter = ATTENDANCE_SCHEDULED_DAY_FILTER
        } else if (!hasAnySchedules && activeClassFilter == ATTENDANCE_SCHEDULED_DAY_FILTER) {
            activeClassFilter = selectedClass
        }
        lastObservedDateKey = dateKey
    }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var statusFilter by remember { mutableStateOf(AttendanceFilterOption.ALL) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingNoteTarget by remember { mutableStateOf<Pair<Student, AttendanceRecord?>?>(null) }
    var confirmedUnscheduledKeys by remember { mutableStateOf(setOf<String>()) }
    var confirmedHolidayKeys by remember { mutableStateOf(setOf<String>()) }
    var pendingWarningAction by remember { mutableStateOf<Triple<String, String, () -> Unit>?>(null) }

    val holidayMatch = remember(snapshot.holidayConfig, selectedDateMillis) {
        snapshot.holidayConfig.matchForDate(selectedDateMillis)
    }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedStudentIds by remember { mutableStateOf(setOf<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    val classStudents = remember(snapshot.students, activeClassFilter, scheduledClassesForDay, hasAnySchedules) {
        when {
            activeClassFilter == ATTENDANCE_SCHEDULED_DAY_FILTER && hasAnySchedules -> {
                if (scheduledClassesForDay.isEmpty()) {
                    emptyList()
                } else {
                    snapshot.students.filter { st ->
                        scheduledClassesForDay.any { it.equals(st.className, ignoreCase = true) }
                    }
                }
            }
            activeClassFilter == GradebookViewModel.ALL_CLASSES || activeClassFilter == ATTENDANCE_SCHEDULED_DAY_FILTER -> {
                snapshot.students
            }
            else -> {
                snapshot.students.filter { it.className.equals(activeClassFilter, ignoreCase = true) }
            }
        }
    }

    val runWithScheduleGuard: (List<String>, () -> Unit) -> Unit = { targetClassNames, proceed ->
        val distinctClasses = targetClassNames.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        val unconfirmedWarnings = distinctClasses.mapNotNull { cls ->
            val warnKey = "$dateKey|${cls.lowercase()}"
            if (warnKey in confirmedUnscheduledKeys) {
                null
            } else {
                snapshot.classWarningForDate(cls, selectedDateMillis)?.let { msg -> warnKey to msg }
            }
        }
        val needsHolidayConfirm = holidayMatch != null && dateKey !in confirmedHolidayKeys
        if (needsHolidayConfirm || unconfirmedWarnings.isNotEmpty()) {
            val messageParts = mutableListOf<String>()
            if (needsHolidayConfirm && holidayMatch != null) {
                messageParts.add(
                    "Tanggal ${JournalPhotoCodec.formatFullDate(selectedDateMillis)} ditandai sebagai hari libur (${holidayMatch.detailLine}). Anda tetap dapat mengisi absensi untuk kegiatan khusus seperti upacara bendera."
                )
            }
            if (unconfirmedWarnings.isNotEmpty()) {
                messageParts.add(unconfirmedWarnings.map { it.second }.distinct().joinToString("\n"))
            }
            val dialogTitle = when {
                needsHolidayConfirm && unconfirmedWarnings.isNotEmpty() -> "Peringatan Hari Libur & Jadwal"
                needsHolidayConfirm -> "Peringatan Hari Libur"
                else -> "Peringatan Kelas Tidak Diajar"
            }
            val keysToConfirm = unconfirmedWarnings.map { it.first }.toSet()
            pendingWarningAction = Triple(dialogTitle, messageParts.joinToString("\n\n")) {
                if (keysToConfirm.isNotEmpty()) {
                    confirmedUnscheduledKeys = confirmedUnscheduledKeys + keysToConfirm
                }
                if (needsHolidayConfirm) {
                    confirmedHolidayKeys = confirmedHolidayKeys + dateKey
                }
                proceed()
            }
        } else {
            proceed()
        }
    }

    val activeClassWarning = remember(snapshot, activeClassFilter, selectedDateMillis, classStudents) {
        when {
            activeClassFilter == ATTENDANCE_SCHEDULED_DAY_FILTER -> null
            activeClassFilter == GradebookViewModel.ALL_CLASSES -> {
                val hasOutOfScheduleStudents = classStudents.any { st ->
                    snapshot.classWarningForDate(st.className, selectedDateMillis) != null
                }
                if (hasOutOfScheduleStudents && hasAnySchedules) {
                    "Menampilkan semua kelas, termasuk kelas yang tidak ada pada jadwal mengajar hari ${selectedDay.label}."
                } else {
                    null
                }
            }
            else -> snapshot.classWarningForDate(activeClassFilter, selectedDateMillis)
        }
    }

    val recordForStudent: (String) -> AttendanceRecord? = { studentId ->
        snapshot.attendanceByKey[GradebookRepository.attendanceDocumentId(dateKey, studentId)]
    }

    val recordedTotal = classStudents.count { recordForStudent(it.id) != null }

    val filteredStudents = remember(classStudents, snapshot.attendanceByKey, dateKey, searchQuery, statusFilter) {
        classStudents.filter { student ->
            val rec = snapshot.attendanceByKey[GradebookRepository.attendanceDocumentId(dateKey, student.id)]
            val queryOk = searchQuery.isBlank() ||
                student.name.contains(searchQuery, ignoreCase = true) ||
                student.nis.contains(searchQuery, ignoreCase = true) ||
                student.className.contains(searchQuery, ignoreCase = true) ||
                (rec?.notes?.contains(searchQuery, ignoreCase = true) == true)
            val statusOk = when (statusFilter) {
                AttendanceFilterOption.ALL -> true
                AttendanceFilterOption.HADIR -> rec?.statusEnum == AttendanceStatus.HADIR
                AttendanceFilterOption.TERLAMBAT -> rec?.statusEnum == AttendanceStatus.TERLAMBAT
                AttendanceFilterOption.IZIN -> rec?.statusEnum == AttendanceStatus.IZIN
                AttendanceFilterOption.SAKIT -> rec?.statusEnum == AttendanceStatus.SAKIT
                AttendanceFilterOption.ALPHA -> rec?.statusEnum == AttendanceStatus.ALPHA
                AttendanceFilterOption.UNMARKED -> rec == null
            }
            queryOk && statusOk
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = filteredStudents.size,
        resetKey = Triple(dateKey, activeClassFilter, statusFilter to searchQuery)
    )
    val pagedStudents = pagination.slice(filteredStudents)
    val pageStartOffset = pagination.startIndex(filteredStudents.size)

    val allDeletableIds = remember(filteredStudents, snapshot.attendanceByKey, dateKey) {
        filteredStudents.mapNotNull { st ->
            val rec = snapshot.attendanceByKey[GradebookRepository.attendanceDocumentId(dateKey, st.id)]
            if (rec != null) st.id else null
        }.toSet()
    }
    val pageDeletableIds = remember(pagedStudents, allDeletableIds) {
        pagedStudents.map { it.id }.filter { it in allDeletableIds }.toSet()
    }

    LaunchedEffect(allDeletableIds) {
        selectedStudentIds = selectedStudentIds.intersect(allDeletableIds)
        if (allDeletableIds.isEmpty()) selectionMode = false
    }

    Column(modifier = modifier.fillMaxSize()) {
        // 2-Tab Bar: Input | Rekap
        AttendanceSubTabBar(
            activeSubTab = activeSubTab,
            onSelectSubTab = { activeSubTab = it }
        )

        if (activeSubTab == AttendanceSubTab.REKAP) {
            AttendanceRecapTabContent(
                snapshot = snapshot,
                selectedClass = selectedClass,
                initialDateMillis = selectedDateMillis,
                onSelectClass = onSelectClass,
                onNavigateToStudents = onNavigateToStudents,
                modifier = Modifier.weight(1f)
            )
        } else {
        // Header + Date Bar + Filters (Tab Input)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Compact Date Selector Card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (holidayMatch != null) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.28f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (holidayMatch != null) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp, vertical = 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onSelectDateMillis(JournalPhotoCodec.shiftDay(selectedDateMillis, -1)) },
                        modifier = Modifier.testTag("attendance_prev_day_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                            contentDescription = "Hari sebelumnya",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) { showDatePicker = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("attendance_date_picker_button")
                    ) {
                        Icon(
                            imageVector = if (holidayMatch != null) Icons.Filled.EventBusy else Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = if (holidayMatch != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = JournalPhotoCodec.formatFullDate(selectedDateMillis),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append("$recordedTotal/${classStudents.size} terabsen")
                                    if (holidayMatch != null) {
                                        append(" • Libur")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (holidayMatch != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isToday) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) {
                                        onSelectDateMillis(System.currentTimeMillis())
                                    }
                                    .testTag("attendance_today_button")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                ) {
                                    Text(
                                        text = "Hari Ini",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { onSelectDateMillis(JournalPhotoCodec.shiftDay(selectedDateMillis, 1)) },
                        modifier = Modifier.testTag("attendance_next_day_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                            contentDescription = "Hari berikutnya",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Sync hint + quick Mark All Hadir button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tersinkron otomatis ke Jurnal Guru & cetak PDF",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (classStudents.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = {
                            runWithScheduleGuard(classStudents.map { it.className }) {
                                val existingIds = classStudents.mapNotNull { st ->
                                    val id = GradebookRepository.attendanceDocumentId(dateKey, st.id)
                                    if (snapshot.attendanceByKey.containsKey(id)) id else null
                                }.toSet()
                                onMarkAllAttendance(
                                    selectedDateMillis,
                                    classStudents,
                                    AttendanceStatus.HADIR,
                                    existingIds
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("attendance_mark_all_hadir")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Semua Hadir", maxLines = 1)
                    }
                }
            }

            // Sinkronisasi Jadwal Mengajar Hari Terpilih (1 baris ringkas)
            if (hasAnySchedules) {
                val singleLineScheduleText = remember(daySchedules, selectedDay) {
                    if (daySchedules.isEmpty()) {
                        "Tidak ada jadwal hari ${selectedDay.label}"
                    } else {
                        val itemsText = daySchedules
                            .sortedBy { it.resolvedStartPeriod }
                            .joinToString("; ") { slot ->
                                val s = slot.resolvedStartPeriod
                                val e = slot.resolvedEndPeriod
                                val range = if (s == e) "$s" else "$s-$e"
                                "${slot.className} ($range)"
                            }
                        "Jadwal hari ${selectedDay.label} (${daySchedules.size}): $itemsText"
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (daySchedules.isNotEmpty()) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        1.dp,
                        if (daySchedules.isNotEmpty()) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attendance_schedule_sync_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = singleLineScheduleText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Single-row Filter Bar: Search (symbol only) + Filter Kelas + Filter Status (+ compact Select)
            if (snapshot.students.isNotEmpty()) {
                val classDropdownOptions = remember(snapshot.availableClasses, hasAnySchedules, scheduledClassesForDay) {
                    buildList {
                        if (hasAnySchedules) add(ATTENDANCE_SCHEDULED_DAY_FILTER)
                        add(GradebookViewModel.ALL_CLASSES)
                        addAll(snapshot.availableClasses)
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
                        testTag = "attendance_search_toggle"
                    )

                    if (snapshot.availableClasses.isNotEmpty()) {
                        FilterDropdown(
                            label = "Kelas",
                            options = classDropdownOptions,
                            selectedOption = activeClassFilter.takeIf { it in classDropdownOptions } ?: classDropdownOptions.first(),
                            optionLabel = { opt ->
                                when (opt) {
                                    ATTENDANCE_SCHEDULED_DAY_FILTER -> if (scheduledClassesForDay.isNotEmpty()) {
                                        "Sesuai Jadwal ${selectedDay.label} (${scheduledClassesForDay.joinToString(", ")})"
                                    } else {
                                        "Sesuai Jadwal ${selectedDay.label} (Kosong)"
                                    }
                                    GradebookViewModel.ALL_CLASSES -> "Semua Kelas"
                                    else -> {
                                        val isScheduled = snapshot.isClassScheduledOnDate(opt, selectedDateMillis)
                                        val warn = snapshot.classWarningForDate(opt, selectedDateMillis)
                                        when {
                                            isScheduled -> "$opt • Jadwal ${selectedDay.label}"
                                            warn != null -> "$opt • Di luar jadwal"
                                            else -> opt
                                        }
                                    }
                                }
                            },
                            selectedValueLabel = { opt ->
                                when (opt) {
                                    ATTENDANCE_SCHEDULED_DAY_FILTER -> if (scheduledClassesForDay.size == 1) {
                                        scheduledClassesForDay.first()
                                    } else {
                                        "Jadwal ${selectedDay.label}"
                                    }
                                    GradebookViewModel.ALL_CLASSES -> "Semua"
                                    else -> opt
                                }
                            },
                            onOptionSelected = { chosen ->
                                activeClassFilter = chosen
                                if (chosen != ATTENDANCE_SCHEDULED_DAY_FILTER) {
                                    onSelectClass(chosen)
                                }
                            },
                            leadingIcon = Icons.Filled.School,
                            compact = true,
                            testTag = "attendance_class_filter_dropdown",
                            modifier = Modifier.weight(1.1f)
                        )
                    }

                    FilterDropdown(
                        label = "Status",
                        options = AttendanceFilterOption.entries,
                        selectedOption = statusFilter,
                        optionLabel = { it.label },
                        selectedValueLabel = { opt ->
                            if (opt == AttendanceFilterOption.ALL) "Semua" else opt.label
                        },
                        onOptionSelected = { statusFilter = it },
                        leadingIcon = Icons.Filled.FilterList,
                        compact = true,
                        testTag = "attendance_status_filter_dropdown",
                        modifier = Modifier.weight(1f)
                    )

                    if (allDeletableIds.isNotEmpty()) {
                        SelectionModeToggleButton(
                            isSelectionMode = selectionMode,
                            compactIconOnly = true,
                            onToggle = {
                                selectionMode = !selectionMode
                                if (!selectionMode) selectedStudentIds = emptySet()
                            },
                            testTag = "attendance_selection_toggle"
                        )
                    }
                }

                ExpandableSearchField(
                    expanded = isSearchExpanded,
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    onCollapse = { isSearchExpanded = false },
                    placeholder = "Cari nama siswa, NIS, atau catatan absensi...",
                    testTag = "attendance_search_input"
                )

                if (activeClassWarning != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("attendance_unscheduled_warning_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = "Peringatan",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Peringatan Kelas Di Luar Jadwal",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = activeClassWarning,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            if (scheduledClassesForDay.isNotEmpty() && activeClassFilter != ATTENDANCE_SCHEDULED_DAY_FILTER) {
                                TextButton(
                                    onClick = { activeClassFilter = ATTENDANCE_SCHEDULED_DAY_FILTER },
                                    modifier = Modifier.testTag("attendance_back_to_scheduled")
                                ) {
                                    Text("Sesuai Jadwal")
                                }
                            }
                        }
                    }
                }

                BulkSelectionActionBar(
                    visible = selectionMode && allDeletableIds.isNotEmpty(),
                    selectedCount = selectedStudentIds.size,
                    pageSelectableIds = pageDeletableIds,
                    allSelectableIds = allDeletableIds,
                    selectedIds = selectedStudentIds,
                    itemLabel = "absensi",
                    onToggleSelectPage = {
                        val allPageSelected = pageDeletableIds.isNotEmpty() && pageDeletableIds.all { it in selectedStudentIds }
                        selectedStudentIds = if (allPageSelected) {
                            selectedStudentIds - pageDeletableIds
                        } else {
                            selectedStudentIds + pageDeletableIds
                        }
                    },
                    onToggleSelectAll = {
                        val allSelected = allDeletableIds.isNotEmpty() && allDeletableIds.all { it in selectedStudentIds }
                        selectedStudentIds = if (allSelected) emptySet() else allDeletableIds
                    },
                    onDeleteSelected = {
                        if (selectedStudentIds.isNotEmpty()) showBulkDeleteConfirm = true
                    },
                    onExitSelectionMode = {
                        selectionMode = false
                        selectedStudentIds = emptySet()
                    },
                    testTagPrefix = "attendance"
                )
            }
        }

        if (snapshot.students.isEmpty()) {
            EmptyStateIllustrationCard(
                title = "Belum Ada Daftar Siswa",
                subtitle = "Tambahkan siswa terlebih dahulu agar Anda dapat mengisi absensi harian (Hadir, Alpha, Izin, Sakit, Terlambat).",
                primaryActionLabel = "Buka Daftar Siswa",
                onPrimaryAction = onNavigateToStudents,
                modifier = Modifier.padding(16.dp)
            )
        } else if (filteredStudents.isEmpty()) {
            val isEmptyDueToNoScheduleToday = activeClassFilter == ATTENDANCE_SCHEDULED_DAY_FILTER &&
                hasAnySchedules &&
                scheduledClassesForDay.isEmpty()
            EmptyStateIllustrationCard(
                title = when {
                    isEmptyDueToNoScheduleToday && holidayMatch != null ->
                        "Hari Libur: ${holidayMatch.primaryTitle}"
                    isEmptyDueToNoScheduleToday ->
                        "Tidak Ada Jadwal Hari ${selectedDay.label}"
                    else -> "Siswa Tidak Ditemukan"
                },
                subtitle = when {
                    isEmptyDueToNoScheduleToday && holidayMatch != null ->
                        "${holidayMatch.detailLine}. Tidak ada jadwal rutin hari ini, namun Anda tetap dapat menampilkan semua kelas untuk mengisi absensi kegiatan khusus (mis. upacara)."
                    isEmptyDueToNoScheduleToday ->
                        "Anda tidak memiliki jadwal mengajar pada hari ${selectedDay.label}. Pilih hari lain atau tampilkan semua kelas jika ingin mengabsen di luar jadwal."
                    else -> "Coba ubah filter kelas, status kehadiran, atau kata kunci pencarian."
                },
                primaryActionLabel = if (isEmptyDueToNoScheduleToday) "Tampilkan Semua Kelas" else "Reset Filter",
                onPrimaryAction = {
                    searchQuery = ""
                    statusFilter = AttendanceFilterOption.ALL
                    activeClassFilter = GradebookViewModel.ALL_CLASSES
                    onSelectClass(GradebookViewModel.ALL_CLASSES)
                },
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "attendance_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredStudents.size,
                        itemLabel = "siswa",
                        testTagPrefix = "attendance_top"
                    )
                }

                itemsIndexed(pagedStudents, key = { _, st -> st.id }) { idx, student ->
                    val record = recordForStudent(student.id)
                    val isSelectable = record != null
                    val isSelected = student.id in selectedStudentIds
                    StudentAttendanceCard(
                        number = pageStartOffset + idx + 1,
                        student = student,
                        record = record,
                        selectionMode = selectionMode,
                        isSelectable = isSelectable,
                        isSelected = isSelected,
                        onToggleSelect = { checked ->
                            if (isSelectable) {
                                selectedStudentIds = if (checked) {
                                    selectedStudentIds + student.id
                                } else {
                                    selectedStudentIds - student.id
                                }
                            }
                        },
                        onSelectStatus = { newStatus ->
                            runWithScheduleGuard(listOf(student.className)) {
                                onSaveAttendance(
                                    selectedDateMillis,
                                    student,
                                    newStatus,
                                    record?.notes.orEmpty(),
                                    record != null
                                )
                            }
                        },
                        onOpenNoteEditor = {
                            editingNoteTarget = student to record
                        }
                    )
                }

                item(key = "attendance_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredStudents.size,
                        itemLabel = "siswa",
                        testTagPrefix = "attendance_bottom",
                        onPageChanged = {
                            scope.launch { listState.animateScrollToItem(0) }
                        }
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { onSelectDateMillis(it) }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("attendance_date_confirm")
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    editingNoteTarget?.let { (student, existingRecord) ->
        AttendanceNoteDialog(
            student = student,
            dateMillis = selectedDateMillis,
            initialStatus = existingRecord?.statusEnum ?: AttendanceStatus.HADIR,
            initialNotes = existingRecord?.notes.orEmpty(),
            onDismiss = { editingNoteTarget = null },
            onSave = { status, noteText ->
                editingNoteTarget = null
                runWithScheduleGuard(listOf(student.className)) {
                    onSaveAttendance(
                        selectedDateMillis,
                        student,
                        status,
                        noteText,
                        existingRecord != null
                    )
                }
            }
        )
    }

    pendingWarningAction?.let { (dialogTitle, warningMsg, onConfirmProceed) ->
        AlertDialog(
            onDismissRequest = { pendingWarningAction = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(dialogTitle) },
            text = {
                Text("$warningMsg\n\nApakah Anda tetap ingin mengisi absensi ini?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingWarningAction = null
                        onConfirmProceed()
                    },
                    modifier = Modifier.testTag("attendance_confirm_unscheduled")
                ) {
                    Text("Tetap Absen")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingWarningAction = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showBulkDeleteConfirm && selectedStudentIds.isNotEmpty()) {
        val count = selectedStudentIds.size
        BulkDeleteConfirmDialog(
            title = "Hapus $count Data Absensi?",
            message = "Sebanyak $count catatan absensi pada tanggal ${JournalPhotoCodec.formatFullDate(selectedDateMillis)} akan dihapus.",
            confirmLabel = "Hapus ($count)",
            onConfirm = {
                onDeleteAttendanceBatch(selectedDateMillis, selectedStudentIds)
                selectedStudentIds = emptySet()
                selectionMode = false
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false },
            confirmTestTag = "confirm_bulk_delete_attendance"
        )
    }
}

@Composable
private fun AttendanceSubTabBar(
    activeSubTab: AttendanceSubTab,
    onSelectSubTab: (AttendanceSubTab) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            AttendanceSubTab.entries.forEach { tab ->
                val isSelected = activeSubTab == tab
                val icon = if (tab == AttendanceSubTab.INPUT) {
                    Icons.Filled.FactCheck
                } else {
                    Icons.Filled.Assessment
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .height(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(role = Role.Tab) { onSelectSubTab(tab) }
                        .testTag(tab.testTag)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AttendanceSummaryPill(
    status: AttendanceStatus,
    count: Int,
    modifier: Modifier = Modifier
) {
    val colors = attendanceColorsFor(status)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.container,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = count.toString(),
                style = MonoScoreSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onContainer
            )
            Text(
                text = status.compactLabel,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StudentAttendanceCard(
    number: Int,
    student: Student,
    record: AttendanceRecord?,
    selectionMode: Boolean,
    isSelectable: Boolean,
    isSelected: Boolean,
    onToggleSelect: (Boolean) -> Unit,
    onSelectStatus: (AttendanceStatus) -> Unit,
    onOpenNoteEditor: () -> Unit
) {
    val activeStatus = record?.statusEnum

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
            .testTag("attendance_student_card_${student.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selectionMode) {
                    Checkbox(
                        checked = isSelected,
                        enabled = isSelectable,
                        onCheckedChange = onToggleSelect,
                        modifier = Modifier.testTag("attendance_checkbox_${student.id}")
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = number.toString(),
                            style = MonoScoreSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = student.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(student.className)
                            if (student.nis.isNotBlank()) append(" • NIS ${student.nis}")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (activeStatus != null) {
                    val statusColors = attendanceColorsFor(activeStatus)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColors.container
                    ) {
                        Text(
                            text = activeStatus.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColors.onContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Belum",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!selectionMode) {
                    IconButton(
                        onClick = onOpenNoteEditor,
                        modifier = Modifier.testTag("attendance_note_button_${student.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.EditNote,
                            contentDescription = "Catatan absensi ${student.name}",
                            tint = if (record?.notes?.isNotBlank() == true) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }

            // 5-status quick selector row (Hadir, Alpha, Izin, Sakit, Terlambat)
            val orderedStatuses = remember {
                listOf(
                    AttendanceStatus.HADIR,
                    AttendanceStatus.ALPHA,
                    AttendanceStatus.IZIN,
                    AttendanceStatus.SAKIT,
                    AttendanceStatus.TERLAMBAT
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                orderedStatuses.forEach { st ->
                    val isCurrent = activeStatus == st
                    val colors = attendanceColorsFor(st)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrent) colors.activeBg else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (isCurrent) 0.dp else 1.dp,
                            color = if (isCurrent) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                enabled = !selectionMode,
                                role = Role.Button,
                                onClick = { onSelectStatus(st) }
                            )
                            .testTag("attendance_status_${student.id}_${st.name.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = st.shortCode,
                                style = MonoScoreSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isCurrent) colors.onActiveBg else colors.onContainer
                            )
                            Text(
                                text = st.compactLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) colors.onActiveBg else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (record?.notes?.isNotBlank() == true) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = !selectionMode, onClick = onOpenNoteEditor)
                ) {
                    Text(
                        text = "Catatan: ${record.notes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AttendanceNoteDialog(
    student: Student,
    dateMillis: Long,
    initialStatus: AttendanceStatus,
    initialNotes: String,
    onDismiss: () -> Unit,
    onSave: (AttendanceStatus, String) -> Unit
) {
    var selectedStatus by remember { mutableStateOf(initialStatus) }
    var noteText by remember { mutableStateOf(initialNotes) }

    val orderedStatuses = remember {
        listOf(
            AttendanceStatus.HADIR,
            AttendanceStatus.ALPHA,
            AttendanceStatus.IZIN,
            AttendanceStatus.SAKIT,
            AttendanceStatus.TERLAMBAT
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = student.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${student.className} • ${JournalPhotoCodec.formatFullDate(dateMillis)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Status Kehadiran",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    orderedStatuses.forEach { st ->
                        val isSelected = selectedStatus == st
                        val colors = attendanceColorsFor(st)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) colors.activeBg else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = if (isSelected) 0.dp else 1.dp,
                                color = if (isSelected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) { selectedStatus = st }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = st.shortCode,
                                    style = MonoScoreSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) colors.onActiveBg else colors.onContainer
                                )
                                Text(
                                    text = st.compactLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) colors.onActiveBg else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(200) },
                    label = { Text("Catatan Kehadiran") },
                    placeholder = { Text("Contoh: Surat dokter, izin keluarga, terlambat 10 menit...") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attendance_note_dialog_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(selectedStatus, noteText.trim()) },
                modifier = Modifier.testTag("attendance_note_dialog_save")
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
