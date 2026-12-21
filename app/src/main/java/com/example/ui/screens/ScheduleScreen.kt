package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BellScheduleConfig
import com.example.data.GeneralSettings
import com.example.data.ScheduleDay
import com.example.data.TeachingSchedule
import com.example.reminder.JournalReminderScheduler
import com.example.ui.GradebookSnapshot
import com.example.ui.GradebookViewModel
import com.example.ui.components.BulkDeleteConfirmDialog
import com.example.ui.components.BulkSelectionActionBar
import com.example.ui.components.ClassFilterDropdown
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.FilterDropdown
import com.example.ui.components.SelectionModeToggleButton
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.MonoScoreSmall
import kotlinx.coroutines.launch
import java.util.Locale

private const val SCHEDULE_CUSTOM_CLASS_OPTION = "__SCHEDULE_CUSTOM_CLASS__"
private const val SCHEDULE_CUSTOM_SUBJECT_OPTION = "__SCHEDULE_CUSTOM_SUBJECT__"

@Composable
fun ScheduleScreen(
    snapshot: GradebookSnapshot,
    selectedClass: String,
    onSelectClass: (String) -> Unit,
    onCreateSchedule: (
        dayOfWeek: Int,
        className: String,
        startPeriod: Int,
        endPeriod: Int,
        subject: String,
        reminderHour: Int,
        reminderMinute: Int,
        reminderEnabled: Boolean,
        notes: String
    ) -> Unit,
    onUpdateSchedule: (
        schedule: TeachingSchedule,
        dayOfWeek: Int,
        className: String,
        startPeriod: Int,
        endPeriod: Int,
        subject: String,
        reminderHour: Int,
        reminderMinute: Int,
        reminderEnabled: Boolean,
        notes: String
    ) -> Unit,
    onSaveBellSchedule: (BellScheduleConfig) -> Unit,
    onToggleReminder: (TeachingSchedule, Boolean) -> Unit,
    onDeleteSchedule: (TeachingSchedule) -> Unit,
    onDeleteSchedulesBatch: (Set<String>) -> Unit,
    onFillJournalFromSchedule: (TeachingSchedule) -> Unit,
    onShowMessage: (String) -> Unit,
    onNavigateToBellSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val todayDay = remember { ScheduleDay.fromDateMillis(System.currentTimeMillis()) }
    val bellSchedule = snapshot.bellSchedule

    var selectedDayFilter by remember { mutableStateOf<ScheduleDay?>(null) }
    var showFormSheet by remember { mutableStateOf(false) }
    var showBellSettingsSheet by remember { mutableStateOf(false) }
    var bellSettingsInitialDay by remember { mutableStateOf<Int?>(null) }
    var editingSchedule by remember { mutableStateOf<TeachingSchedule?>(null) }
    var deletingSchedule by remember { mutableStateOf<TeachingSchedule?>(null) }

    var selectionMode by remember { mutableStateOf(false) }
    var selectedScheduleIds by remember { mutableStateOf(setOf<String>()) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(JournalReminderScheduler.canPostNotifications(context))
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || JournalReminderScheduler.canPostNotifications(context)
        if (hasNotifPermission) {
            JournalReminderScheduler.syncReminders(context, snapshot.schedules)
            onShowMessage("Izin notifikasi pengingat jurnal aktif")
        } else {
            onShowMessage("Izin notifikasi ditolak. Aktifkan di Pengaturan perangkat agar pengingat muncul.")
        }
    }

    val knownClasses = snapshot.allKnownClasses
    val dayFilterOptions = remember { listOf<ScheduleDay?>(null) + ScheduleDay.entries }

    val filteredSchedules = remember(snapshot.schedules, selectedClass, selectedDayFilter) {
        snapshot.schedules.filter { item ->
            val classOk = selectedClass == GradebookViewModel.ALL_CLASSES ||
                item.className.equals(selectedClass, ignoreCase = true)
            val dayOk = selectedDayFilter == null || item.dayEnum == selectedDayFilter
            classOk && dayOk
        }
    }

    val activeReminderCount = remember(snapshot.schedules) {
        snapshot.schedules.count { it.reminderEnabled }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pagination = rememberPaginationState(
        totalItems = filteredSchedules.size,
        resetKey = selectedClass to selectedDayFilter
    )
    val pagedSchedules = pagination.slice(filteredSchedules)

    val filteredIds = remember(filteredSchedules) { filteredSchedules.map { it.id }.toSet() }
    val pageIds = remember(pagedSchedules) { pagedSchedules.map { it.id }.toSet() }

    LaunchedEffect(filteredIds) {
        selectedScheduleIds = selectedScheduleIds.intersect(filteredIds)
        if (filteredIds.isEmpty()) selectionMode = false
    }

    val defaultClassSuggestion = remember(selectedClass, knownClasses) {
        if (selectedClass != GradebookViewModel.ALL_CLASSES) selectedClass
        else knownClasses.firstOrNull() ?: "X IPA 1"
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header + Notification Permission Strip + Dropdown Filters + Selection Bar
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
                        text = "Jadwal Mengajar",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${snapshot.schedules.size} jadwal • $activeReminderCount pengingat aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalIconButton(
                    onClick = { onNavigateToBellSettings?.invoke() ?: run { showBellSettingsSheet = true } },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("open_bell_schedule_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Schedule,
                        contentDescription = "Atur Jam",
                        modifier = Modifier.size(22.dp)
                    )
                }
                FilledIconButton(
                    onClick = {
                        editingSchedule = null
                        showFormSheet = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("create_schedule_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Tambah Jadwal",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Single-row Filters: Filter Kelas + Filter Hari + Tombol Pilih
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (knownClasses.isNotEmpty()) {
                    ClassFilterDropdown(
                        availableClasses = knownClasses,
                        selectedClass = selectedClass,
                        onSelectClass = onSelectClass,
                        compact = true,
                        testTag = "schedule_class_filter_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                }
                FilterDropdown(
                    label = "Hari",
                    options = dayFilterOptions,
                    selectedOption = selectedDayFilter,
                    optionLabel = { day ->
                        if (day == null) "Semua Hari (${snapshot.schedules.size})"
                        else {
                            val count = snapshot.schedules.count { it.dayEnum == day }
                            val suffix = if (day == todayDay) " • Hari Ini" else ""
                            "${day.label}$suffix ($count)"
                        }
                    },
                    selectedValueLabel = { day ->
                        if (day == null) "Semua" else day.label
                    },
                    onOptionSelected = { selectedDayFilter = it },
                    leadingIcon = Icons.Filled.CalendarMonth,
                    compact = true,
                    testTag = "schedule_day_filter_dropdown",
                    modifier = Modifier.weight(1f)
                )
                if (filteredSchedules.isNotEmpty()) {
                    SelectionModeToggleButton(
                        isSelectionMode = selectionMode,
                        compactIconOnly = knownClasses.isNotEmpty(),
                        onToggle = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedScheduleIds = emptySet()
                        },
                        testTag = "schedule_selection_toggle"
                    )
                }
            }

            BulkSelectionActionBar(
                visible = selectionMode && filteredSchedules.isNotEmpty(),
                selectedCount = selectedScheduleIds.size,
                pageSelectableIds = pageIds,
                allSelectableIds = filteredIds,
                selectedIds = selectedScheduleIds,
                itemLabel = "jadwal",
                onToggleSelectPage = {
                    val allPageSelected = pageIds.isNotEmpty() && pageIds.all { it in selectedScheduleIds }
                    selectedScheduleIds = if (allPageSelected) {
                        selectedScheduleIds - pageIds
                    } else {
                        selectedScheduleIds + pageIds
                    }
                },
                onToggleSelectAll = {
                    val allSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedScheduleIds }
                    selectedScheduleIds = if (allSelected) emptySet() else filteredIds
                },
                onDeleteSelected = {
                    if (selectedScheduleIds.isNotEmpty()) showBulkDeleteConfirm = true
                },
                onExitSelectionMode = {
                    selectionMode = false
                    selectedScheduleIds = emptySet()
                },
                testTagPrefix = "schedule"
            )
        }

        if (filteredSchedules.isEmpty()) {
            EmptyStateIllustrationCard(
                title = if (snapshot.schedules.isEmpty()) "Belum Ada Jadwal Mengajar" else "Jadwal Tidak Ditemukan",
                subtitle = if (snapshot.schedules.isEmpty()) {
                    "Masukkan jadwal mengajar Anda (hari, kelas, jam ke-, dan jam pengingat) agar PenGuru mengingatkan pengisian jurnal secara otomatis."
                } else {
                    "Tidak ada jadwal mengajar pada filter hari atau kelas yang dipilih."
                },
                primaryActionLabel = if (snapshot.schedules.isEmpty()) "Tambah Jadwal Pertama" else "Reset Filter",
                onPrimaryAction = {
                    if (snapshot.schedules.isEmpty()) {
                        editingSchedule = null
                        showFormSheet = true
                    } else {
                        selectedDayFilter = null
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
                item(key = "schedule_pagination_top") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredSchedules.size,
                        itemLabel = "jadwal",
                        testTagPrefix = "schedule_top"
                    )
                }

                items(pagedSchedules, key = { it.id }) { schedule ->
                    val isSelected = schedule.id in selectedScheduleIds
                    val isToday = schedule.dayEnum == todayDay
                    val isFilledToday = isToday && snapshot.isJournalFilledForSchedule(schedule)
                    ScheduleListCard(
                        schedule = schedule,
                        bellSchedule = bellSchedule,
                        isToday = isToday,
                        isFilledToday = isFilledToday,
                        selectionMode = selectionMode,
                        isSelected = isSelected,
                        onCardClick = {
                            if (selectionMode) {
                                selectedScheduleIds = if (isSelected) {
                                    selectedScheduleIds - schedule.id
                                } else {
                                    selectedScheduleIds + schedule.id
                                }
                            } else {
                                editingSchedule = schedule
                                showFormSheet = true
                            }
                        },
                        onToggleSelect = { checked ->
                            selectedScheduleIds = if (checked) {
                                selectedScheduleIds + schedule.id
                            } else {
                                selectedScheduleIds - schedule.id
                            }
                        },
                        onToggleReminder = { enabled ->
                            if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            onToggleReminder(schedule, enabled)
                        },
                        onFillJournal = { onFillJournalFromSchedule(schedule) },
                        onEdit = {
                            editingSchedule = schedule
                            showFormSheet = true
                        },
                        onDelete = { deletingSchedule = schedule }
                    )
                }

                item(key = "schedule_pagination_bottom") {
                    UniformPaginationBar(
                        state = pagination,
                        totalItems = filteredSchedules.size,
                        itemLabel = "jadwal",
                        testTagPrefix = "schedule_bottom",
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
        ScheduleFormSheet(
            initialSchedule = editingSchedule,
            bellSchedule = bellSchedule,
            generalSettings = snapshot.generalSettings,
            availableClasses = knownClasses,
            defaultClassName = defaultClassSuggestion,
            defaultDay = selectedDayFilter ?: todayDay,
            onOpenBellSettings = { dayIso ->
                bellSettingsInitialDay = dayIso
                showBellSettingsSheet = true
            },
            onDismiss = { showFormSheet = false },
            onShowMessage = onShowMessage,
            onSave = { dayOfWeek, className, startPeriod, endPeriod, subject, hour, minute, enabled, notes ->
                if (enabled && !hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                val target = editingSchedule
                if (target == null) {
                    onCreateSchedule(dayOfWeek, className, startPeriod, endPeriod, subject, hour, minute, enabled, notes)
                } else {
                    onUpdateSchedule(target, dayOfWeek, className, startPeriod, endPeriod, subject, hour, minute, enabled, notes)
                }
                showFormSheet = false
            }
        )
    }

    if (showBellSettingsSheet) {
        BellScheduleSettingsSheet(
            initialConfig = bellSchedule,
            onDismiss = {
                showBellSettingsSheet = false
                bellSettingsInitialDay = null
            },
            onSave = { updated ->
                onSaveBellSchedule(updated)
                showBellSettingsSheet = false
                bellSettingsInitialDay = null
            },
            onShowMessage = onShowMessage,
            initialDayOfWeek = bellSettingsInitialDay
        )
    }

    deletingSchedule?.let { schedule ->
        AlertDialog(
            onDismissRequest = { deletingSchedule = null },
            title = { Text("Hapus Jadwal Mengajar?") },
            text = {
                Text("Jadwal ${schedule.dayEnum.label} • ${schedule.className} (Jam ke- ${schedule.lessonHour}) dan pengingatnya akan dihapus.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSchedule(schedule)
                        deletingSchedule = null
                    },
                    modifier = Modifier.testTag("confirm_delete_schedule")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSchedule = null }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showBulkDeleteConfirm && selectedScheduleIds.isNotEmpty()) {
        val count = selectedScheduleIds.size
        BulkDeleteConfirmDialog(
            title = "Hapus $count Jadwal Terpilih?",
            message = "Sebanyak $count jadwal mengajar beserta pengingat notifikasinya akan dihapus permanen.",
            confirmLabel = "Hapus ($count)",
            onConfirm = {
                onDeleteSchedulesBatch(selectedScheduleIds)
                selectedScheduleIds = emptySet()
                selectionMode = false
                showBulkDeleteConfirm = false
            },
            onDismiss = { showBulkDeleteConfirm = false },
            confirmTestTag = "confirm_bulk_delete_schedules"
        )
    }
}

@Composable
private fun ScheduleListCard(
    schedule: TeachingSchedule,
    bellSchedule: BellScheduleConfig,
    isToday: Boolean,
    isFilledToday: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onCardClick: () -> Unit,
    onToggleSelect: (Boolean) -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onFillJournal: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val clockRange = remember(schedule, bellSchedule) { schedule.clockRangeText(bellSchedule) }
    val durationLabel = remember(schedule, bellSchedule) { schedule.durationLabel(bellSchedule) }
    val periodLabel = remember(schedule) { schedule.formattedPeriodLabel }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = when {
            selectionMode && isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.22f)
            isToday -> MaterialTheme.colorScheme.surface
            else -> MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if ((selectionMode && isSelected) || isToday) 1.5.dp else 1.dp,
            color = when {
                selectionMode && isSelected -> MaterialTheme.colorScheme.error
                isToday -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onCardClick)
            .testTag("schedule_card_${schedule.id}")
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
                            modifier = Modifier.testTag("schedule_checkbox_${schedule.id}")
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isToday) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = if (isToday) "${schedule.dayEnum.label} • Hari Ini" else schedule.dayEnum.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isToday) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Jam ke-$periodLabel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (!selectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("edit_schedule_${schedule.id}")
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
                            modifier = Modifier.testTag("delete_schedule_${schedule.id}")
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = schedule.className,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (clockRange.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (durationLabel.isNotBlank()) {
                                    "Pukul $clockRange ($durationLabel)"
                                } else {
                                    "Pukul $clockRange"
                                },
                                style = MonoScoreSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (schedule.subject.isNotBlank()) {
                        Text(
                            text = schedule.subject,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (schedule.notes.isNotBlank()) {
                        Text(
                            text = schedule.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!selectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (schedule.reminderEnabled) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccessAlarm,
                                    contentDescription = null,
                                    tint = if (schedule.reminderEnabled) MaterialTheme.colorScheme.onTertiaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = schedule.formattedReminderTime,
                                    style = MonoScoreSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (schedule.reminderEnabled) MaterialTheme.colorScheme.onTertiaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = schedule.reminderEnabled,
                            onCheckedChange = onToggleReminder,
                            modifier = Modifier.testTag("schedule_reminder_switch_${schedule.id}")
                        )
                    }
                }
            }

            if (isToday && !selectionMode) {
                if (isFilledToday) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Jurnal mengajar hari ini sudah diisi",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                } else {
                    FilledTonalButton(
                        onClick = onFillJournal,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("schedule_fill_journal_${schedule.id}")
                    ) {
                        Icon(Icons.Filled.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Isi Jurnal Hari Ini (${schedule.className} • Jam ${schedule.lessonHour})")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleFormSheet(
    initialSchedule: TeachingSchedule?,
    bellSchedule: BellScheduleConfig,
    generalSettings: GeneralSettings,
    availableClasses: List<String>,
    defaultClassName: String,
    defaultDay: ScheduleDay,
    onOpenBellSettings: (dayOfWeek: Int) -> Unit,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSave: (
        dayOfWeek: Int,
        className: String,
        startPeriod: Int,
        endPeriod: Int,
        subject: String,
        reminderHour: Int,
        reminderMinute: Int,
        reminderEnabled: Boolean,
        notes: String
    ) -> Unit
) {
    var selectedDay by remember { mutableStateOf(initialSchedule?.dayEnum ?: defaultDay) }
    val dayBell = remember(bellSchedule, selectedDay) { bellSchedule.forDay(selectedDay.isoDay) }
    val isCustomDayBell = remember(bellSchedule, selectedDay) { bellSchedule.hasCustomDay(selectedDay.isoDay) }
    val maxPeriods = dayBell.safeMaxPeriods
    val minPeriod = if (dayBell.includePeriodZero) 0 else 1

    val initialClass = initialSchedule?.className.orEmpty().ifBlank { defaultClassName }
    val classOptions = remember(availableClasses) {
        if (availableClasses.isEmpty()) emptyList()
        else availableClasses + SCHEDULE_CUSTOM_CLASS_OPTION
    }
    var selectedClassOption by remember {
        mutableStateOf(
            when {
                availableClasses.isEmpty() -> SCHEDULE_CUSTOM_CLASS_OPTION
                initialClass in availableClasses -> initialClass
                initialClass.isNotBlank() -> SCHEDULE_CUSTOM_CLASS_OPTION
                else -> availableClasses.first()
            }
        )
    }
    var customClassText by remember { mutableStateOf(initialClass) }

    val initialStart = (initialSchedule?.resolvedStartPeriod ?: 1).coerceIn(minPeriod, maxPeriods)
    val initialEnd = (initialSchedule?.resolvedEndPeriod ?: 2.coerceAtMost(maxPeriods)).coerceIn(initialStart, maxPeriods)
    var startPeriod by remember { mutableIntStateOf(initialStart) }
    var endPeriod by remember { mutableIntStateOf(initialEnd) }

    // Clamp if teacher switches to a day with fewer maxPeriods (e.g., Jumat max 9) or toggles Jam ke-0
    LaunchedEffect(minPeriod, maxPeriods) {
        if (startPeriod < minPeriod) startPeriod = minPeriod
        if (startPeriod > maxPeriods) startPeriod = maxPeriods
        if (endPeriod > maxPeriods) endPeriod = maxPeriods
        if (endPeriod < startPeriod) endPeriod = startPeriod
    }

    val startPeriodOptions = remember(minPeriod, maxPeriods) { (minPeriod..maxPeriods).toList() }
    val endPeriodOptions = remember(startPeriod, maxPeriods) { (startPeriod..maxPeriods).toList() }

    val startSlot = dayBell.periodSlot(startPeriod)
    val endSlot = dayBell.periodSlot(endPeriod)
    val resolvedClockRange = dayBell.clockRangeForPeriods(startPeriod, endPeriod)
    val totalDurationMins = dayBell.totalDurationMinutesForRange(startPeriod, endPeriod)
    val resolvedDurationLabel = if (totalDurationMins > 0) BellScheduleConfig.formatDuration(totalDurationMins) else ""
    val breaksInside = remember(dayBell, startPeriod, endPeriod) {
        dayBell.breaksInsideRange(startPeriod, endPeriod)
    }

    val resolvedClassName = if (selectedClassOption == SCHEDULE_CUSTOM_CLASS_OPTION || availableClasses.isEmpty()) {
        customClassText.trim()
    } else {
        selectedClassOption.trim()
    }

    val classMatchedSubjects = remember(generalSettings, resolvedClassName) {
        generalSettings.subjectsForClass(resolvedClassName)
    }
    val allConfiguredSubjects = remember(generalSettings) {
        generalSettings.allSubjects
    }

    val initialMatchedSubjects = remember(generalSettings, initialClass) {
        generalSettings.subjectsForClass(initialClass)
    }
    val initialSubjectValue = initialSchedule?.subject ?: when {
        initialMatchedSubjects.isNotEmpty() -> initialMatchedSubjects.first()
        else -> ""
    }
    var subject by remember { mutableStateOf(initialSubjectValue) }
    var isCustomSubjectSelected by remember {
        mutableStateOf(
            initialMatchedSubjects.size >= 2 &&
                initialSubjectValue.isNotBlank() &&
                initialMatchedSubjects.none { it.equals(initialSubjectValue, ignoreCase = true) }
        )
    }
    var lastAutoAppliedClass by remember {
        mutableStateOf<String?>(initialSchedule?.className ?: initialClass.takeIf { it.isNotBlank() })
    }

    // Automatically sync Mata Pelajaran whenever the teacher selects or changes Kelas
    LaunchedEffect(resolvedClassName, classMatchedSubjects) {
        val isSameAsLast = lastAutoAppliedClass != null &&
            lastAutoAppliedClass.equals(resolvedClassName, ignoreCase = true)
        if (!isSameAsLast) {
            lastAutoAppliedClass = resolvedClassName
            when {
                classMatchedSubjects.size == 1 -> {
                    subject = classMatchedSubjects.first()
                    isCustomSubjectSelected = false
                }
                classMatchedSubjects.size >= 2 -> {
                    val existingMatch = classMatchedSubjects.firstOrNull { it.equals(subject, ignoreCase = true) }
                    subject = existingMatch ?: classMatchedSubjects.first()
                    isCustomSubjectSelected = false
                }
                else -> {
                    isCustomSubjectSelected = false
                }
            }
        } else if (classMatchedSubjects.size >= 2 && subject.isBlank() && !isCustomSubjectSelected) {
            subject = classMatchedSubjects.first()
        } else if (classMatchedSubjects.size == 1 && subject.isBlank()) {
            subject = classMatchedSubjects.first()
        }
    }

    var hasCustomReminderTime by remember { mutableStateOf(initialSchedule != null) }
    var reminderHour by remember {
        mutableIntStateOf(initialSchedule?.reminderHour ?: (endSlot?.endHour ?: 8))
    }
    var reminderMinute by remember {
        mutableIntStateOf(initialSchedule?.reminderMinute ?: (endSlot?.endMinute ?: 30))
    }
    LaunchedEffect(dayBell, endPeriod, hasCustomReminderTime) {
        if (!hasCustomReminderTime) {
            dayBell.periodSlot(endPeriod)?.let { s ->
                reminderHour = s.endHour
                reminderMinute = s.endMinute
            }
        }
    }
    var reminderEnabled by remember { mutableStateOf(initialSchedule?.reminderEnabled ?: true) }
    var notes by remember { mutableStateOf(initialSchedule?.notes ?: "") }
    var showTimePicker by remember { mutableStateOf(false) }
    var showValidationError by remember { mutableStateOf(false) }
    var showUntaughtClassDialog by remember { mutableStateOf(false) }

    val assignedClasses = remember(generalSettings) { generalSettings.allAssignedClasses }
    val untaughtClassWarning = remember(assignedClasses, resolvedClassName, generalSettings) {
        if (assignedClasses.isNotEmpty() &&
            resolvedClassName.isNotBlank() &&
            assignedClasses.none { it.equals(resolvedClassName, ignoreCase = true) }
        ) {
            "Kelas $resolvedClassName tidak termasuk dalam daftar kelas yang Anda ajar di Pengaturan Umum (${generalSettings.displayClassesSummary})."
        } else {
            null
        }
    }

    val formattedTime = String.format(Locale.US, "%02d:%02d", reminderHour, reminderMinute)
    val periodRangeLabel = BellScheduleConfig.formatPeriodRangeLabel(startPeriod, endPeriod)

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
                text = if (initialSchedule == null) "Tambah Jadwal Mengajar" else "Ubah Jadwal Mengajar",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 1. Hari selector
            FilterDropdown(
                label = "Hari Mengajar *",
                options = ScheduleDay.entries,
                selectedOption = selectedDay,
                optionLabel = { it.label },
                onOptionSelected = { selectedDay = it },
                leadingIcon = Icons.Filled.CalendarMonth,
                testTag = "schedule_form_day_dropdown"
            )

            // 2. Kelas selector
            if (classOptions.isNotEmpty()) {
                FilterDropdown(
                    label = "Kelas *",
                    options = classOptions,
                    selectedOption = selectedClassOption,
                    optionLabel = { opt ->
                        if (opt == SCHEDULE_CUSTOM_CLASS_OPTION) {
                            "Ketik Kelas Lainnya..."
                        } else if (assignedClasses.isNotEmpty() && assignedClasses.none { it.equals(opt, ignoreCase = true) }) {
                            "$opt • Tidak diajar"
                        } else {
                            opt
                        }
                    },
                    onOptionSelected = { selectedClassOption = it },
                    leadingIcon = Icons.Filled.School,
                    testTag = "schedule_form_class_dropdown"
                )
            }
            if (selectedClassOption == SCHEDULE_CUSTOM_CLASS_OPTION || availableClasses.isEmpty()) {
                OutlinedTextField(
                    value = customClassText,
                    onValueChange = {
                        customClassText = it.take(50)
                        showValidationError = false
                    },
                    label = { Text("Nama Kelas *") },
                    placeholder = { Text("Contoh: X IPA 1") },
                    isError = showValidationError && resolvedClassName.isBlank(),
                    supportingText = if (showValidationError && resolvedClassName.isBlank()) {
                        { Text("Kelas wajib diisi") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_form_class_input")
                )
            }

            if (untaughtClassWarning != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_untaught_warning_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = "Peringatan",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Peringatan Kelas Tidak Diajar",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = untaughtClassWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // 3. Dari Jam ke- ... Sampai Jam ke- ... (Dropdown 1..maxPeriods, max 11)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterDropdown(
                        label = "Dari Jam ke- *",
                        options = startPeriodOptions,
                        selectedOption = startPeriod,
                        optionLabel = { p ->
                            val slot = dayBell.periodSlot(p)
                            if (slot != null) "Jam $p (${slot.formattedStart})" else "Jam ke-$p"
                        },
                        onOptionSelected = { chosen ->
                            startPeriod = chosen
                            if (endPeriod < chosen) {
                                endPeriod = chosen
                            }
                            if (!hasCustomReminderTime) {
                                dayBell.periodSlot(endPeriod)?.let { s ->
                                    reminderHour = s.endHour
                                    reminderMinute = s.endMinute
                                }
                            }
                        },
                        leadingIcon = Icons.Filled.Schedule,
                        testTag = "schedule_form_start_period_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                    FilterDropdown(
                        label = "Sampai Jam ke- *",
                        options = endPeriodOptions,
                        selectedOption = endPeriod,
                        optionLabel = { p ->
                            val slot = dayBell.periodSlot(p)
                            if (slot != null) "Jam $p (${slot.formattedEnd})" else "Jam ke-$p"
                        },
                        onOptionSelected = { chosen ->
                            endPeriod = chosen
                            if (!hasCustomReminderTime) {
                                dayBell.periodSlot(chosen)?.let { s ->
                                    reminderHour = s.endHour
                                    reminderMinute = s.endMinute
                                }
                            }
                        },
                        leadingIcon = Icons.Filled.Schedule,
                        testTag = "schedule_form_end_period_dropdown",
                        modifier = Modifier.weight(1f)
                    )
                }

                // Live Clock Time Preview Strip from Bell Schedule Settings (per selected day)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (startPeriod == endPeriod) {
                                            "Jam ke-$startPeriod"
                                        } else {
                                            "Dari Jam ke-$startPeriod sampai Jam ke-$endPeriod"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    if (isCustomDayBell) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer
                                        ) {
                                            Text(
                                                text = "Khusus ${selectedDay.label}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                if (resolvedClockRange.isNotBlank()) {
                                    Text(
                                        text = if (resolvedDurationLabel.isNotBlank()) {
                                            "Pukul $resolvedClockRange • $resolvedDurationLabel"
                                        } else {
                                            "Pukul $resolvedClockRange"
                                        },
                                        style = MonoScoreSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            TextButton(
                                onClick = { onOpenBellSettings(selectedDay.isoDay) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("schedule_form_open_bell_settings")
                            ) {
                                Text("Atur Jam")
                            }
                        }
                        if (breaksInside.isNotEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.FreeBreakfast,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Diselingi ${breaksInside.joinToString(", ") { "${it.label} (${it.formattedRange})" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Mata Pelajaran — otomatis dari Pengaturan Umum, atau dropdown pilihan jika >= 2 mapel di kelas yang sama
            if (classMatchedSubjects.size >= 2) {
                val dropdownOptions = remember(classMatchedSubjects) {
                    classMatchedSubjects + SCHEDULE_CUSTOM_SUBJECT_OPTION
                }
                val selectedDropdownVal = if (isCustomSubjectSelected) {
                    SCHEDULE_CUSTOM_SUBJECT_OPTION
                } else {
                    classMatchedSubjects.firstOrNull { it.equals(subject, ignoreCase = true) }
                        ?: classMatchedSubjects.first()
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterDropdown(
                        label = "Mata Pelajaran (${resolvedClassName.ifBlank { "Kelas" }})",
                        options = dropdownOptions,
                        selectedOption = selectedDropdownVal,
                        optionLabel = { opt ->
                            if (opt == SCHEDULE_CUSTOM_SUBJECT_OPTION) "Ketik Mata Pelajaran Lainnya..." else opt
                        },
                        onOptionSelected = { chosen ->
                            if (chosen == SCHEDULE_CUSTOM_SUBJECT_OPTION) {
                                isCustomSubjectSelected = true
                                if (classMatchedSubjects.any { it.equals(subject, ignoreCase = true) }) {
                                    subject = ""
                                }
                            } else {
                                isCustomSubjectSelected = false
                                subject = chosen
                            }
                        },
                        leadingIcon = Icons.Filled.MenuBook,
                        testTag = "schedule_form_subject_dropdown"
                    )
                    Text(
                        text = "Tersedia ${classMatchedSubjects.size} mata pelajaran untuk kelas $resolvedClassName sesuai Pengaturan Umum.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    if (isCustomSubjectSelected) {
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it.take(80) },
                            label = { Text("Mata Pelajaran Lainnya") },
                            placeholder = { Text("Ketik nama mata pelajaran") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("schedule_form_subject_input")
                        )
                    }
                }
            } else if (classMatchedSubjects.size == 1) {
                val autoSubject = classMatchedSubjects.first()
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it.take(80) },
                    label = { Text("Mata Pelajaran") },
                    placeholder = { Text(autoSubject) },
                    leadingIcon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
                    supportingText = {
                        Text(
                            text = if (subject.equals(autoSubject, ignoreCase = true)) {
                                "Terisi otomatis dari Pengaturan Umum ($resolvedClassName)"
                            } else {
                                "Default Pengaturan Umum: $autoSubject"
                            },
                            color = MaterialTheme.colorScheme.secondary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("schedule_form_subject_input")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (allConfiguredSubjects.size >= 2) {
                        val fallbackOptions = remember(allConfiguredSubjects) {
                            allConfiguredSubjects + SCHEDULE_CUSTOM_SUBJECT_OPTION
                        }
                        val matchedFallback = allConfiguredSubjects.firstOrNull { it.equals(subject, ignoreCase = true) }
                        val selectedFallback = if (isCustomSubjectSelected || (subject.isNotBlank() && matchedFallback == null)) {
                            SCHEDULE_CUSTOM_SUBJECT_OPTION
                        } else {
                            matchedFallback ?: SCHEDULE_CUSTOM_SUBJECT_OPTION
                        }
                        FilterDropdown(
                            label = "Pilih Mata Pelajaran (Pengaturan Umum)",
                            options = fallbackOptions,
                            selectedOption = selectedFallback,
                            optionLabel = { opt ->
                                if (opt == SCHEDULE_CUSTOM_SUBJECT_OPTION) "Ketik Manual..." else opt
                            },
                            onOptionSelected = { chosen ->
                                if (chosen == SCHEDULE_CUSTOM_SUBJECT_OPTION) {
                                    isCustomSubjectSelected = true
                                } else {
                                    isCustomSubjectSelected = false
                                    subject = chosen
                                }
                            },
                            leadingIcon = Icons.Filled.MenuBook,
                            testTag = "schedule_form_subject_dropdown"
                        )
                    }
                    if (allConfiguredSubjects.size < 2 || isCustomSubjectSelected || allConfiguredSubjects.none { it.equals(subject, ignoreCase = true) }) {
                        OutlinedTextField(
                            value = subject,
                            onValueChange = { subject = it.take(80) },
                            label = { Text("Mata Pelajaran (Opsional)") },
                            placeholder = { Text("Contoh: Fisika, Matematika, Bahasa Indonesia") },
                            supportingText = if (allConfiguredSubjects.isNotEmpty() && resolvedClassName.isNotBlank()) {
                                {
                                    Text("Kelas $resolvedClassName belum dicentang pada mata pelajaran di Pengaturan Umum.")
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("schedule_form_subject_input")
                        )
                    }
                }
            }

            // 5. Reminder Time Picker Card + Toggle + Quick Sync to Period Start/End
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pengingat Pengisian Jurnal",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Notifikasi mingguan setiap hari ${selectedDay.label} (Jam ke-$periodRangeLabel)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = reminderEnabled,
                            onCheckedChange = { reminderEnabled = it },
                            modifier = Modifier.testTag("schedule_form_reminder_switch")
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { showTimePicker = true }
                            .testTag("schedule_form_time_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccessAlarm,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = "Waktu Pengingat",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Pukul $formattedTime",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            Text(
                                text = "Ubah Jam",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (startSlot != null && endSlot != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    reminderHour = startSlot.startHour
                                    reminderMinute = startSlot.startMinute
                                    hasCustomReminderTime = true
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("schedule_sync_start_time")
                            ) {
                                Text("Mulai (${startSlot.formattedStart})", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = {
                                    reminderHour = endSlot.endHour
                                    reminderMinute = endSlot.endMinute
                                    hasCustomReminderTime = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("schedule_sync_end_time")
                            ) {
                                Text("Selesai (${endSlot.formattedEnd})", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // 6. Catatan / Ruang Kelas
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(200) },
                label = { Text("Catatan / Ruang (Opsional)") },
                placeholder = { Text("Contoh: Lab Fisika Lt. 2, bawa alat praktikum") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_form_notes_input")
            )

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
                        if (resolvedClassName.isBlank()) {
                            showValidationError = true
                            onShowMessage("Nama kelas wajib diisi terlebih dahulu.")
                        } else if (untaughtClassWarning != null) {
                            showUntaughtClassDialog = true
                        } else {
                            onSave(
                                selectedDay.isoDay,
                                resolvedClassName,
                                startPeriod,
                                endPeriod.coerceAtLeast(startPeriod),
                                subject.trim(),
                                reminderHour,
                                reminderMinute,
                                reminderEnabled,
                                notes.trim()
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("schedule_form_save_button")
                ) {
                    Text(if (initialSchedule == null) "Simpan Jadwal" else "Simpan Perubahan")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showUntaughtClassDialog && untaughtClassWarning != null) {
        AlertDialog(
            onDismissRequest = { showUntaughtClassDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Peringatan Kelas Tidak Diajar") },
            text = {
                Text("$untaughtClassWarning\n\nApakah Anda tetap ingin menyimpan jadwal mengajar untuk kelas $resolvedClassName?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUntaughtClassDialog = false
                        onSave(
                            selectedDay.isoDay,
                            resolvedClassName,
                            startPeriod,
                            endPeriod.coerceAtLeast(startPeriod),
                            subject.trim(),
                            reminderHour,
                            reminderMinute,
                            reminderEnabled,
                            notes.trim()
                        )
                    },
                    modifier = Modifier.testTag("schedule_confirm_untaught_save")
                ) {
                    Text("Tetap Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUntaughtClassDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pilih Waktu Pengingat") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        reminderHour = timePickerState.hour
                        reminderMinute = timePickerState.minute
                        hasCustomReminderTime = true
                        showTimePicker = false
                    },
                    modifier = Modifier.testTag("schedule_time_confirm")
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Batal")
                }
            }
        )
    }
}
