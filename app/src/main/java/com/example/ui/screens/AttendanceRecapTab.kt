package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.JournalPhotoCodec
import com.example.data.Student
import com.example.ui.GradebookSnapshot
import com.example.ui.GradebookViewModel
import com.example.ui.components.ClassFilterDropdown
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.ExpandableSearchField
import com.example.ui.components.FilterDropdown
import com.example.ui.components.SearchIconToggleButton
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.MonoScoreSmall
import com.example.ui.theme.ScoreExcellentBg
import com.example.ui.theme.ScoreExcellentBgDark
import com.example.ui.theme.ScoreExcellentFg
import com.example.ui.theme.ScoreExcellentFgDark
import com.example.ui.theme.ScoreFairBg
import com.example.ui.theme.ScoreFairBgDark
import com.example.ui.theme.ScoreFairFg
import com.example.ui.theme.ScoreFairFgDark
import com.example.ui.theme.ScoreLowBg
import com.example.ui.theme.ScoreLowBgDark
import com.example.ui.theme.ScoreLowFg
import com.example.ui.theme.ScoreLowFgDark
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

private val INDONESIAN_MONTHS = listOf(
    "Januari", "Februari", "Maret", "April", "Mei", "Juni",
    "Juli", "Agustus", "September", "Oktober", "November", "Desember"
)

private val INDONESIAN_MONTHS_SHORT = listOf(
    "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
    "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
)

internal data class AttendanceMonthOption(
    val year: Int,
    val monthZeroBased: Int
) : Comparable<AttendanceMonthOption> {
    val monthKey: String
        get() = String.format(Locale.US, "%04d-%02d", year, monthZeroBased + 1)

    val label: String
        get() = "${INDONESIAN_MONTHS[monthZeroBased.coerceIn(0, 11)]} $year"

    val shortLabel: String
        get() = "${INDONESIAN_MONTHS_SHORT[monthZeroBased.coerceIn(0, 11)]} $year"

    override fun compareTo(other: AttendanceMonthOption): Int {
        val yearCmp = year.compareTo(other.year)
        return if (yearCmp != 0) yearCmp else monthZeroBased.compareTo(other.monthZeroBased)
    }

    companion object {
        fun fromMillis(millis: Long): AttendanceMonthOption {
            val cal = Calendar.getInstance().apply {
                timeInMillis = if (millis > 0L) millis else System.currentTimeMillis()
            }
            return AttendanceMonthOption(
                year = cal.get(Calendar.YEAR),
                monthZeroBased = cal.get(Calendar.MONTH)
            )
        }

        fun fromDateKeyOrMillis(dateKey: String, dateMillis: Long): AttendanceMonthOption {
            val parts = dateKey.trim().split("-")
            if (parts.size >= 2) {
                val y = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                if (y != null && m != null && m in 1..12) {
                    return AttendanceMonthOption(year = y, monthZeroBased = m - 1)
                }
            }
            return fromMillis(dateMillis)
        }
    }
}

private data class StudentMonthlyAttendanceRow(
    val student: Student,
    val hadir: Int,
    val terlambat: Int,
    val izin: Int,
    val sakit: Int,
    val alpha: Int
) {
    val totalRecorded: Int get() = hadir + terlambat + izin + sakit + alpha
    val attendancePercent: Int?
        get() = if (totalRecorded > 0) ((hadir + terlambat) * 100) / totalRecorded else null
}

private fun AttendanceRecord.resolvedMonthKey(): String {
    val key = dateKey.trim()
    if (key.length >= 7 && key[4] == '-') {
        return key.substring(0, 7)
    }
    val derived = JournalPhotoCodec.toDateKey(dateMillis)
    return if (derived.length >= 7) derived.substring(0, 7) else ""
}

@Composable
internal fun AttendanceRecapTabContent(
    snapshot: GradebookSnapshot,
    selectedClass: String,
    initialDateMillis: Long,
    onSelectClass: (String) -> Unit,
    onNavigateToStudents: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentMonth = remember(initialDateMillis) {
        AttendanceMonthOption.fromMillis(initialDateMillis)
    }

    val availableMonths = remember(snapshot.attendance, currentMonth) {
        val set = linkedSetOf<AttendanceMonthOption>()
        // Include all 12 months of the active year for easy browsing
        for (m in 0..11) {
            set.add(AttendanceMonthOption(currentMonth.year, m))
        }
        // Include any additional years/months that have existing attendance records
        snapshot.attendance.forEach { rec ->
            set.add(AttendanceMonthOption.fromDateKeyOrMillis(rec.dateKey, rec.dateMillis))
        }
        set.sortedDescending()
    }

    var selectedMonth by remember { mutableStateOf(currentMonth) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }

    // Default to a single class when available, synced with global selectedClass
    val defaultRecapClass = remember(selectedClass, snapshot.availableClasses) {
        when {
            selectedClass != GradebookViewModel.ALL_CLASSES &&
                snapshot.availableClasses.any { it.equals(selectedClass, ignoreCase = true) } -> selectedClass
            snapshot.availableClasses.isNotEmpty() -> snapshot.availableClasses.first()
            else -> GradebookViewModel.ALL_CLASSES
        }
    }
    var recapClassFilter by remember { mutableStateOf(defaultRecapClass) }

    LaunchedEffect(snapshot.availableClasses) {
        if (recapClassFilter != GradebookViewModel.ALL_CLASSES &&
            snapshot.availableClasses.none { it.equals(recapClassFilter, ignoreCase = true) }
        ) {
            recapClassFilter = snapshot.availableClasses.firstOrNull() ?: GradebookViewModel.ALL_CLASSES
        }
    }

    val classStudents = remember(snapshot.students, recapClassFilter) {
        if (recapClassFilter == GradebookViewModel.ALL_CLASSES) {
            snapshot.students
        } else {
            snapshot.students.filter { it.className.equals(recapClassFilter, ignoreCase = true) }
        }
    }

    val classStudentIds = remember(classStudents) {
        classStudents.map { it.id }.toSet()
    }

    // All attendance records within the selected month for the filtered class
    val monthlyRecords = remember(snapshot.attendance, selectedMonth, classStudentIds) {
        snapshot.attendance.filter { rec ->
            rec.studentId in classStudentIds && rec.resolvedMonthKey() == selectedMonth.monthKey
        }
    }

    val recordedDaysInMonth = remember(monthlyRecords) {
        monthlyRecords.map { it.dateKey }.filter { it.isNotBlank() }.distinct().size
    }

    // Aggregate counts for the 5-Status Summary Strip at the top of the Rekap tab
    val totalHadir = remember(monthlyRecords) { monthlyRecords.count { it.statusEnum == AttendanceStatus.HADIR } }
    val totalTerlambat = remember(monthlyRecords) { monthlyRecords.count { it.statusEnum == AttendanceStatus.TERLAMBAT } }
    val totalIzin = remember(monthlyRecords) { monthlyRecords.count { it.statusEnum == AttendanceStatus.IZIN } }
    val totalSakit = remember(monthlyRecords) { monthlyRecords.count { it.statusEnum == AttendanceStatus.SAKIT } }
    val totalAlpha = remember(monthlyRecords) { monthlyRecords.count { it.statusEnum == AttendanceStatus.ALPHA } }

    // Per-student monthly summary rows
    val studentRows = remember(classStudents, monthlyRecords, searchQuery) {
        val recordsByStudent = monthlyRecords.groupBy { it.studentId }
        classStudents
            .filter { student ->
                searchQuery.isBlank() ||
                    student.name.contains(searchQuery, ignoreCase = true) ||
                    student.nis.contains(searchQuery, ignoreCase = true) ||
                    student.className.contains(searchQuery, ignoreCase = true)
            }
            .map { student ->
                val recs = recordsByStudent[student.id].orEmpty()
                StudentMonthlyAttendanceRow(
                    student = student,
                    hadir = recs.count { it.statusEnum == AttendanceStatus.HADIR },
                    terlambat = recs.count { it.statusEnum == AttendanceStatus.TERLAMBAT },
                    izin = recs.count { it.statusEnum == AttendanceStatus.IZIN },
                    sakit = recs.count { it.statusEnum == AttendanceStatus.SAKIT },
                    alpha = recs.count { it.statusEnum == AttendanceStatus.ALPHA }
                )
            }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = studentRows.size,
        resetKey = Triple(recapClassFilter, selectedMonth.monthKey, searchQuery)
    )
    val pagedRows = pagination.slice(studentRows)
    val pageStartOffset = pagination.startIndex(studentRows.size)

    Column(modifier = modifier.fillMaxSize()) {
        // Top Recap Summary Cards + Class & Month Filters
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 5-Status Summary Strip (Hadir, Terlambat, Izin, Sakit, Alpha)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("attendance_recap_summary_strip"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AttendanceSummaryPill(
                    status = AttendanceStatus.HADIR,
                    count = totalHadir,
                    modifier = Modifier.weight(1f)
                )
                AttendanceSummaryPill(
                    status = AttendanceStatus.TERLAMBAT,
                    count = totalTerlambat,
                    modifier = Modifier.weight(1f)
                )
                AttendanceSummaryPill(
                    status = AttendanceStatus.IZIN,
                    count = totalIzin,
                    modifier = Modifier.weight(1f)
                )
                AttendanceSummaryPill(
                    status = AttendanceStatus.SAKIT,
                    count = totalSakit,
                    modifier = Modifier.weight(1f)
                )
                AttendanceSummaryPill(
                    status = AttendanceStatus.ALPHA,
                    count = totalAlpha,
                    modifier = Modifier.weight(1f)
                )
            }

            // Single-row Filter Bar: Search (symbol only) + Filter Kelas + Filter Bulan
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (snapshot.students.isNotEmpty()) {
                    SearchIconToggleButton(
                        expanded = isSearchExpanded,
                        hasActiveQuery = searchQuery.isNotBlank(),
                        onToggle = { isSearchExpanded = !isSearchExpanded },
                        testTag = "attendance_recap_search_toggle"
                    )
                }

                if (snapshot.availableClasses.isNotEmpty()) {
                    ClassFilterDropdown(
                        availableClasses = snapshot.availableClasses,
                        selectedClass = recapClassFilter,
                        onSelectClass = { chosen ->
                            recapClassFilter = chosen
                            onSelectClass(chosen)
                        },
                        compact = true,
                        testTag = "attendance_recap_class_filter",
                        modifier = Modifier.weight(1f)
                    )
                }

                FilterDropdown(
                    label = "Bulan",
                    options = availableMonths,
                    selectedOption = selectedMonth,
                    optionLabel = { opt ->
                        val count = snapshot.attendance.count { rec ->
                            rec.studentId in classStudentIds && rec.resolvedMonthKey() == opt.monthKey
                        }
                        if (count > 0) "${opt.label} ($count)" else opt.label
                    },
                    selectedValueLabel = { it.shortLabel },
                    onOptionSelected = { selectedMonth = it },
                    leadingIcon = Icons.Filled.CalendarMonth,
                    compact = true,
                    testTag = "attendance_recap_month_filter",
                    modifier = Modifier.weight(1f)
                )
            }

            ExpandableSearchField(
                expanded = isSearchExpanded,
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onCollapse = { isSearchExpanded = false },
                placeholder = "Cari nama siswa atau NIS di rekap bulan ini...",
                testTag = "attendance_recap_search_input"
            )

            // Concise single-line period & coverage summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rekap ${selectedMonth.label} • ${studentRows.size} siswa",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$recordedDaysInMonth hari tercatat",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        if (snapshot.students.isEmpty()) {
            EmptyStateIllustrationCard(
                title = "Belum Ada Daftar Siswa",
                subtitle = "Tambahkan siswa terlebih dahulu agar rekap absensi bulanan dapat ditampilkan.",
                primaryActionLabel = "Buka Daftar Siswa",
                onPrimaryAction = onNavigateToStudents,
                modifier = Modifier.padding(16.dp)
            )
        } else if (studentRows.isEmpty()) {
            EmptyStateIllustrationCard(
                title = "Siswa Tidak Ditemukan",
                subtitle = "Coba ubah filter kelas atau kata kunci pencarian.",
                primaryActionLabel = "Reset Filter",
                onPrimaryAction = {
                    searchQuery = ""
                    recapClassFilter = GradebookViewModel.ALL_CLASSES
                    onSelectClass(GradebookViewModel.ALL_CLASSES)
                },
                modifier = Modifier.padding(16.dp)
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "attendance_recap_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = studentRows.size,
                        itemLabel = "siswa",
                        testTagPrefix = "attendance_recap_top"
                    )
                }

                itemsIndexed(pagedRows, key = { _, row -> row.student.id }) { idx, row ->
                    StudentMonthlyAttendanceCard(
                        number = pageStartOffset + idx + 1,
                        row = row
                    )
                }

                item(key = "attendance_recap_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = studentRows.size,
                        itemLabel = "siswa",
                        testTagPrefix = "attendance_recap_bottom",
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

@Composable
private fun StudentMonthlyAttendanceCard(
    number: Int,
    row: StudentMonthlyAttendanceRow
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pct = row.attendancePercent
    val (pctBg, pctFg) = when {
        pct == null -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        pct >= 90 -> if (isDark) ScoreExcellentBgDark to ScoreExcellentFgDark else ScoreExcellentBg to ScoreExcellentFg
        pct >= 75 -> if (isDark) ScoreFairBgDark to ScoreFairFgDark else ScoreFairBg to ScoreFairFg
        else -> if (isDark) ScoreLowBgDark to ScoreLowFgDark else ScoreLowBg to ScoreLowFg
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("attendance_recap_student_card_${row.student.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.size(30.dp)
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
                        text = row.student.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(row.student.className)
                            if (row.student.nis.isNotBlank()) append(" • NIS ${row.student.nis}")
                            append(" • ${row.totalRecorded} hari")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pctBg
                ) {
                    Text(
                        text = if (pct != null) "$pct%" else "—",
                        style = MonoScoreSmall,
                        fontWeight = FontWeight.Bold,
                        color = pctFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Monthly breakdown across all 5 statuses
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                MonthlyStatusMiniCell(
                    status = AttendanceStatus.HADIR,
                    count = row.hadir,
                    modifier = Modifier.weight(1f)
                )
                MonthlyStatusMiniCell(
                    status = AttendanceStatus.TERLAMBAT,
                    count = row.terlambat,
                    modifier = Modifier.weight(1f)
                )
                MonthlyStatusMiniCell(
                    status = AttendanceStatus.IZIN,
                    count = row.izin,
                    modifier = Modifier.weight(1f)
                )
                MonthlyStatusMiniCell(
                    status = AttendanceStatus.SAKIT,
                    count = row.sakit,
                    modifier = Modifier.weight(1f)
                )
                MonthlyStatusMiniCell(
                    status = AttendanceStatus.ALPHA,
                    count = row.alpha,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MonthlyStatusMiniCell(
    status: AttendanceStatus,
    count: Int,
    modifier: Modifier = Modifier
) {
    val colors = attendanceColorsFor(status)
    val hasCount = count > 0
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (hasCount) colors.container else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (hasCount) colors.activeBg.copy(alpha = 0.25f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 3.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = count.toString(),
                style = MonoScoreSmall,
                fontWeight = FontWeight.Bold,
                color = if (hasCount) colors.onContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = status.compactLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (hasCount) colors.onContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
