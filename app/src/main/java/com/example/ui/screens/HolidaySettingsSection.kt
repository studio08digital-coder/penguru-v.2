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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.HolidayCategory
import com.example.data.HolidayConfig
import com.example.data.HolidayEntry
import com.example.data.JournalPhotoCodec
import com.example.data.ScheduleDay
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HolidaySettingsCard(
    holidayConfig: HolidayConfig,
    onSaveHolidayConfig: (HolidayConfig, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showFormSheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<HolidayEntry?>(null) }
    var deletingEntry by remember { mutableStateOf<HolidayEntry?>(null) }

    val weeklySummaryText = remember(holidayConfig.sortedWeeklyOffDays) {
        if (holidayConfig.sortedWeeklyOffDays.isEmpty()) {
            "Tidak ada libur pekan"
        } else {
            holidayConfig.sortedWeeklyOffDays.joinToString(", ") { ScheduleDay.fromIsoDay(it).shortLabel }
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("general_holiday_settings_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.EventBusy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Hari Libur & Kegiatan",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "$weeklySummaryText • ${holidayConfig.sortedEntries.size} tgl",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Libur Pekan (Weekly Off-Days)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Libur Pekan (Rutin Mingguan)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ScheduleDay.entries.forEach { day ->
                        val isOff = day.isoDay in holidayConfig.sortedWeeklyOffDays
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isOff) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isOff) 1.2.dp else 1.dp,
                                color = if (isOff) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Checkbox) {
                                    val nextDays = if (isOff) {
                                        holidayConfig.sortedWeeklyOffDays - day.isoDay
                                    } else {
                                        (holidayConfig.sortedWeeklyOffDays + day.isoDay).distinct().sorted()
                                    }
                                    onSaveHolidayConfig(
                                        holidayConfig.copy(weeklyOffDays = nextDays),
                                        if (isOff) {
                                            "${day.label} dihapus dari libur pekan"
                                        } else {
                                            "${day.label} ditandai sebagai libur pekan"
                                        }
                                    )
                                }
                                .testTag("holiday_weekly_day_${day.isoDay}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = day.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isOff) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isOff) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Ketuk hari untuk menandai libur pekan (mis. Sab & Min untuk 5 hari sekolah).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Daftar Tanggal Merah / Libur Semester / Kegiatan Tertentu
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tanggal Merah, Libur Semester & Kegiatan",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (holidayConfig.sortedEntries.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Belum ada tanggal merah atau libur khusus. Absensi & jurnal tetap dapat diisi saat hari libur (mis. upacara 17 Agustus) dengan peringatan otomatis.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        holidayConfig.sortedEntries.forEach { entry ->
                            HolidayEntryRow(
                                entry = entry,
                                onEdit = {
                                    editingEntry = entry
                                    showFormSheet = true
                                },
                                onDelete = { deletingEntry = entry }
                            )
                        }
                    }
                }

                FilledTonalButton(
                    onClick = {
                        editingEntry = null
                        showFormSheet = true
                    },
                    enabled = holidayConfig.sortedEntries.size < HolidayConfig.MAX_HOLIDAY_ENTRIES,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("holiday_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Tambah Tanggal Merah / Libur / Kegiatan",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showFormSheet) {
        HolidayEntryFormSheet(
            editingEntry = editingEntry,
            onDismiss = {
                showFormSheet = false
                editingEntry = null
            },
            onSave = { savedEntry ->
                val updatedEntries = if (editingEntry != null) {
                    holidayConfig.sortedEntries.map { if (it.id == savedEntry.id) savedEntry else it }
                } else {
                    (holidayConfig.sortedEntries + savedEntry).take(HolidayConfig.MAX_HOLIDAY_ENTRIES)
                }
                onSaveHolidayConfig(
                    holidayConfig.copy(entries = updatedEntries),
                    if (editingEntry != null) {
                        "Hari libur \"${savedEntry.title}\" diperbarui"
                    } else {
                        "Hari libur \"${savedEntry.title}\" ditambahkan"
                    }
                )
                showFormSheet = false
                editingEntry = null
            }
        )
    }

    deletingEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingEntry = null },
            title = { Text("Hapus Hari Libur?") },
            text = {
                Text("Hapus \"${target.title}\" (${target.formattedDateRange()}) dari daftar hari libur?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val remaining = holidayConfig.sortedEntries.filterNot { it.id == target.id }
                        onSaveHolidayConfig(
                            holidayConfig.copy(entries = remaining),
                            "\"${target.title}\" dihapus dari daftar hari libur"
                        )
                        deletingEntry = null
                    },
                    modifier = Modifier.testTag("holiday_confirm_delete_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingEntry = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun HolidayEntryRow(
    entry: HolidayEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeBg = when (entry.category) {
        HolidayCategory.NASIONAL -> MaterialTheme.colorScheme.errorContainer
        HolidayCategory.SEMESTER -> MaterialTheme.colorScheme.tertiaryContainer
        HolidayCategory.KEGIATAN -> MaterialTheme.colorScheme.secondaryContainer
        HolidayCategory.LAINNYA -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val badgeFg = when (entry.category) {
        HolidayCategory.NASIONAL -> MaterialTheme.colorScheme.onErrorContainer
        HolidayCategory.SEMESTER -> MaterialTheme.colorScheme.onTertiaryContainer
        HolidayCategory.KEGIATAN -> MaterialTheme.colorScheme.onSecondaryContainer
        HolidayCategory.LAINNYA -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("holiday_entry_row_${entry.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeBg
                    ) {
                        Text(
                            text = entry.category.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = entry.formattedDateRange(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (entry.notes.isNotBlank()) {
                    Text(
                        text = entry.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("holiday_edit_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = "Ubah ${entry.title}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("holiday_delete_${entry.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Hapus ${entry.title}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HolidayEntryFormSheet(
    editingEntry: HolidayEntry?,
    onDismiss: () -> Unit,
    onSave: (HolidayEntry) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val todayKey = remember { JournalPhotoCodec.toDateKey(System.currentTimeMillis()) }

    var title by remember(editingEntry) { mutableStateOf(editingEntry?.title ?: "") }
    var category by remember(editingEntry) { mutableStateOf(editingEntry?.category ?: HolidayCategory.NASIONAL) }
    var startDateKey by remember(editingEntry) { mutableStateOf(editingEntry?.safeStartDateKey ?: todayKey) }
    var isDateRange by remember(editingEntry) { mutableStateOf(editingEntry?.isDateRange ?: false) }
    var endDateKey by remember(editingEntry) { mutableStateOf(editingEntry?.safeEndDateKey ?: todayKey) }
    var notes by remember(editingEntry) { mutableStateOf(editingEntry?.notes ?: "") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (editingEntry == null) "Tambah Hari Libur / Kegiatan" else "Ubah Hari Libur / Kegiatan",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Quick Presets (for fast entry)
            if (editingEntry == null) {
                val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            category = HolidayCategory.NASIONAL
                            title = "HUT Kemerdekaan RI (17 Agustus)"
                            startDateKey = "$currentYear-08-17"
                            endDateKey = "$currentYear-08-17"
                            isDateRange = false
                            notes = "Libur nasional — siswa tetap absen untuk upacara bendera"
                            errorMessage = null
                        },
                        label = { Text("17 Agustus (HUT RI)") },
                        modifier = Modifier.testTag("holiday_preset_hut_ri")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            category = HolidayCategory.SEMESTER
                            title = "Libur Semester"
                            isDateRange = true
                            notes = "Libur akhir semester"
                            errorMessage = null
                        },
                        label = { Text("Libur Semester") },
                        modifier = Modifier.testTag("holiday_preset_semester")
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            category = HolidayCategory.KEGIATAN
                            title = "Kegiatan Madrasah / Class Meeting"
                            isDateRange = false
                            notes = "KBM diganti kegiatan sekolah"
                            errorMessage = null
                        },
                        label = { Text("Kegiatan Sekolah") },
                        modifier = Modifier.testTag("holiday_preset_kegiatan")
                    )
                }
            }

            // Category chips
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Jenis Hari Libur",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HolidayCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.shortLabel) },
                            modifier = Modifier.testTag("holiday_category_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(80)
                    errorMessage = null
                },
                label = { Text("Nama Hari Libur / Kegiatan *") },
                placeholder = { Text("Mis. HUT RI 17 Agustus, Libur Semester Ganjil") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("holiday_title_input")
            )

            // Range switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Rentang Beberapa Hari",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Aktifkan untuk libur semester atau cuti bersama",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isDateRange,
                    onCheckedChange = { enabled ->
                        isDateRange = enabled
                        if (!enabled) {
                            endDateKey = startDateKey
                        } else if (endDateKey < startDateKey) {
                            endDateKey = startDateKey
                        }
                    },
                    modifier = Modifier.testTag("holiday_range_switch")
                )
            }

            // Date pickers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { pickingStartDate = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("holiday_start_date_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isDateRange) {
                            "Mulai: ${HolidayEntry.formatDateKeyShort(startDateKey)}"
                        } else {
                            HolidayEntry.formatDateKeyShort(startDateKey)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isDateRange) {
                    OutlinedButton(
                        onClick = { pickingEndDate = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("holiday_end_date_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Selesai: ${HolidayEntry.formatDateKeyShort(endDateKey)}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(120) },
                label = { Text("Catatan (Opsional)") },
                placeholder = { Text("Mis. Siswa tetap absen untuk upacara bendera") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("holiday_notes_input")
            )

            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Batal")
                }
                Button(
                    onClick = {
                        val cleanTitle = title.trim()
                        if (cleanTitle.isEmpty()) {
                            errorMessage = "Nama hari libur atau kegiatan wajib diisi."
                            return@Button
                        }
                        val resolvedEnd = if (isDateRange && endDateKey >= startDateKey) endDateKey else startDateKey
                        val entry = HolidayEntry(
                            id = editingEntry?.id ?: "h${System.currentTimeMillis()}",
                            startDateKey = startDateKey,
                            endDateKey = resolvedEnd,
                            category = category,
                            title = cleanTitle,
                            notes = notes.trim()
                        )
                        onSave(entry)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("holiday_save_button")
                ) {
                    Text(if (editingEntry == null) "Simpan" else "Perbarui")
                }
            }
        }
    }

    if (pickingStartDate) {
        val initialMillis = remember(startDateKey) {
            HolidayEntry.dateKeyToMillis(startDateKey) ?: System.currentTimeMillis()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { chosen ->
                            val newStart = JournalPhotoCodec.toDateKey(chosen)
                            startDateKey = newStart
                            if (!isDateRange || endDateKey < newStart) {
                                endDateKey = newStart
                            }
                        }
                        pickingStartDate = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (pickingEndDate) {
        val initialMillis = remember(endDateKey) {
            HolidayEntry.dateKeyToMillis(endDateKey) ?: System.currentTimeMillis()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { chosen ->
                            val newEnd = JournalPhotoCodec.toDateKey(chosen)
                            endDateKey = if (newEnd < startDateKey) startDateKey else newEnd
                        }
                        pickingEndDate = false
                    }
                ) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
