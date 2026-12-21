package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FreeBreakfast
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.BellScheduleConfig
import com.example.data.BreakTimeSlot
import com.example.data.DayBellSchedule
import com.example.data.PeriodTimeSlot
import com.example.data.ScheduleDay
import com.example.ui.components.FilterDropdown
import com.example.ui.theme.MonoScoreSmall
import java.util.Locale

private sealed interface BellTimePickerTarget {
    val title: String
    val initialHour: Int
    val initialMinute: Int

    data class AutoStart(override val initialHour: Int, override val initialMinute: Int) : BellTimePickerTarget {
        override val title: String = "Mulai Jam ke-1"
    }

    data class PeriodStart(
        val periodNumber: Int,
        override val initialHour: Int,
        override val initialMinute: Int
    ) : BellTimePickerTarget {
        override val title: String = "Dari Pukul — Jam ke-$periodNumber"
    }

    data class PeriodEnd(
        val periodNumber: Int,
        override val initialHour: Int,
        override val initialMinute: Int
    ) : BellTimePickerTarget {
        override val title: String = "Sampai Pukul — Jam ke-$periodNumber"
    }

    data class BreakStart(
        val index: Int,
        val label: String,
        override val initialHour: Int,
        override val initialMinute: Int
    ) : BellTimePickerTarget {
        override val title: String = "Dari Pukul — $label"
    }

    data class BreakEnd(
        val index: Int,
        val label: String,
        override val initialHour: Int,
        override val initialMinute: Int
    ) : BellTimePickerTarget {
        override val title: String = "Sampai Pukul — $label"
    }
}

private data class EditableBreakItem(
    val enabled: Boolean,
    val slot: BreakTimeSlot
)

private data class EditableDayBellDraft(
    val maxPeriods: Int,
    val includePeriodZero: Boolean,
    val periodSlots: List<PeriodTimeSlot>,
    val editableBreaks: List<EditableBreakItem>,
    val autoStartHour: Int,
    val autoStartMinute: Int,
    val autoDurationMinutes: Int
) {
    fun toDayBellSchedule(): DayBellSchedule {
        val safeMax = maxPeriods.coerceIn(1, BellScheduleConfig.MAX_ALLOWED_PERIODS)
        val maxAfter = (safeMax - 1).coerceAtLeast(0)
        val minAfter = if (includePeriodZero) 0 else 1
        val activeBreaks = editableBreaks.filter { it.enabled }.mapIndexed { idx, item ->
            item.slot.copy(
                label = item.slot.label.trim().ifBlank { "Istirahat ${idx + 1}" },
                afterPeriod = if (maxAfter >= minAfter) {
                    item.slot.afterPeriod.coerceIn(minAfter, maxAfter)
                } else minAfter
            )
        }
        return DayBellSchedule(
            maxPeriods = safeMax,
            includePeriodZero = includePeriodZero,
            periods = periodSlots,
            breaks = activeBreaks
        )
    }

    fun validate(contextName: String): String? {
        val safeMax = maxPeriods.coerceIn(1, BellScheduleConfig.MAX_ALLOWED_PERIODS)
        val activeNums = (if (includePeriodZero) listOf(0) else emptyList()) + (1..safeMax).toList()
        val byNum = periodSlots.associateBy { it.periodNumber }
        val invalidPeriod = activeNums.mapNotNull { byNum[it] }.firstOrNull { !it.isTimeRangeValid }
        if (invalidPeriod != null) {
            return "[$contextName] Jam selesai Jam ke-${invalidPeriod.periodNumber} harus lebih besar dari jam mulai."
        }
        val activeBreaks = editableBreaks.filter { it.enabled }
        val invalidBreak = activeBreaks.firstOrNull { !it.slot.isTimeRangeValid }
        if (invalidBreak != null) {
            val label = invalidBreak.slot.label.ifBlank { "Istirahat" }
            return "[$contextName] Jam selesai $label harus lebih besar dari jam mulai."
        }
        return null
    }

    companion object {
        private val standardDurations = listOf(30, 35, 40, 45, 50, 60)

        fun fromDaySchedule(
            schedule: DayBellSchedule,
            isCustomized: Boolean
        ): EditableDayBellDraft {
            val fullPeriods = (0..BellScheduleConfig.MAX_ALLOWED_PERIODS).map { num ->
                schedule.periodSlot(num)
                    ?: if (num == 0) BellScheduleConfig.defaultPeriodZero()
                    else PeriodTimeSlot(num, 7, 0, 7, 45)
            }
            val defaults = BellScheduleConfig.defaultBreaks()
            val existing = schedule.breaks.take(BellScheduleConfig.MAX_BREAKS)
            val breaksList = (0 until BellScheduleConfig.MAX_BREAKS).map { idx ->
                val saved = existing.getOrNull(idx)
                if (saved != null) {
                    EditableBreakItem(enabled = true, slot = saved)
                } else {
                    val fallback = defaults.getOrElse(idx) {
                        BreakTimeSlot("Istirahat ${idx + 1}", 3 + idx * 3, 9, 15, 9, 30)
                    }
                    EditableBreakItem(enabled = !isCustomized, slot = fallback)
                }
            }
            val firstPeriod = fullPeriods.firstOrNull { it.periodNumber == 1 } ?: PeriodTimeSlot(1, 7, 0, 7, 45)
            val guessedDuration = firstPeriod.rawDurationMinutes.takeIf { it in standardDurations } ?: 45
            return EditableDayBellDraft(
                maxPeriods = schedule.safeMaxPeriods,
                includePeriodZero = schedule.includePeriodZero,
                periodSlots = fullPeriods,
                editableBreaks = breaksList,
                autoStartHour = firstPeriod.startHour,
                autoStartMinute = firstPeriod.startMinute,
                autoDurationMinutes = guessedDuration
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BellScheduleSettingsSheet(
    initialConfig: BellScheduleConfig,
    onDismiss: () -> Unit,
    onSave: (BellScheduleConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    initialDayOfWeek: Int? = null
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        BellScheduleSettingsContent(
            initialConfig = initialConfig,
            onSave = onSave,
            onShowMessage = onShowMessage,
            onDismiss = onDismiss,
            initialDayOfWeek = initialDayOfWeek
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BellScheduleSettingsContent(
    initialConfig: BellScheduleConfig,
    onSave: (BellScheduleConfig) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: (() -> Unit)? = null,
    initialDayOfWeek: Int? = null,
    modifier: Modifier = Modifier
) {
    var defaultDraft by remember(initialConfig) {
        mutableStateOf(
            EditableDayBellDraft.fromDaySchedule(
                schedule = initialConfig.defaultDaySchedule,
                isCustomized = initialConfig.isCustomized
            )
        )
    }
    var dayOverrideDrafts by remember(initialConfig) {
        mutableStateOf(
            initialConfig.dayOverrides.mapValues { (_, ds) ->
                EditableDayBellDraft.fromDaySchedule(ds, isCustomized = true)
            }
        )
    }

    // null = Standar (Semua Hari); 1..7 = Senin..Minggu
    var selectedDayKey by remember(initialDayOfWeek) { mutableStateOf(initialDayOfWeek) }
    var showAutoHelper by remember { mutableStateOf(true) }
    var inlineFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var activeTimePicker by remember { mutableStateOf<BellTimePickerTarget?>(null) }

    val selectedDayEnum = selectedDayKey?.let { ScheduleDay.fromIsoDay(it) }
    val isDayCustomActive = selectedDayKey == null || (selectedDayKey in dayOverrideDrafts)
    val activeDraft: EditableDayBellDraft = if (selectedDayKey == null) {
        defaultDraft
    } else {
        dayOverrideDrafts[selectedDayKey] ?: defaultDraft
    }

    fun updateActiveDraft(transform: (EditableDayBellDraft) -> EditableDayBellDraft) {
        val day = selectedDayKey
        if (day == null) {
            defaultDraft = transform(defaultDraft)
        } else {
            val current = dayOverrideDrafts[day] ?: defaultDraft
            dayOverrideDrafts = dayOverrideDrafts + (day to transform(current))
        }
    }

    val dayScopeOptions = remember { listOf<Int?>(null) + ScheduleDay.entries.map { it.isoDay } }
    val periodCountOptions = remember { (1..BellScheduleConfig.MAX_ALLOWED_PERIODS).toList() }
    val durationOptions = remember { listOf(30, 35, 40, 45, 50, 60) }

    val maxPeriods = activeDraft.maxPeriods
    val includePeriodZero = activeDraft.includePeriodZero
    val periodSlots = activeDraft.periodSlots
    val editableBreaks = activeDraft.editableBreaks

    val afterPeriodOptions = remember(maxPeriods, includePeriodZero) {
        val start = if (includePeriodZero) 0 else 1
        if (maxPeriods <= 1) {
            if (includePeriodZero) listOf(0) else emptyList()
        } else {
            (start until maxPeriods).toList()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = if (onDismiss == null) 16.dp else 20.dp,
                vertical = if (onDismiss == null) 10.dp else 6.dp
            ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pengaturan Jam Pelajaran",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Atur jadwal jam standar dan bedakan untuk hari tertentu (misal Senin apel atau Jumat sholat Jumat).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = {
                    val def = BellScheduleConfig.defaultConfig()
                    if (selectedDayKey == null) {
                        defaultDraft = EditableDayBellDraft.fromDaySchedule(def.defaultDaySchedule, isCustomized = false)
                        inlineFeedbackMessage = "Pengaturan Standar dikembalikan ke bawaan (Jam ke-0 s.d. 10 & 2 istirahat)."
                    } else {
                        val day = selectedDayKey!!
                        val dayName = ScheduleDay.fromIsoDay(day).label
                        dayOverrideDrafts = dayOverrideDrafts - day
                        inlineFeedbackMessage = "Hari $dayName dikembalikan mengikuti Pengaturan Standar."
                    }
                },
                modifier = Modifier.testTag("bell_settings_reset_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = "Reset pengaturan jam",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Day Selector Dropdown + Quick Day Status Pills
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterDropdown(
                    label = "Hari Pengaturan",
                    options = dayScopeOptions,
                    selectedOption = selectedDayKey,
                    optionLabel = { dayKey ->
                        if (dayKey == null) {
                            "Standar (Berlaku Semua Hari • ${defaultDraft.maxPeriods} Jam)"
                        } else {
                            val d = ScheduleDay.fromIsoDay(dayKey)
                            val custom = dayOverrideDrafts[dayKey]
                            if (custom != null) {
                                "${d.label} — Khusus (${custom.maxPeriods} Jam)"
                            } else {
                                "${d.label} (Ikut Standar)"
                            }
                        }
                    },
                    onOptionSelected = { nextDay ->
                        selectedDayKey = nextDay
                        inlineFeedbackMessage = null
                    },
                    leadingIcon = Icons.Filled.CalendarToday,
                    testTag = "bell_day_selector_dropdown"
                )

                // Quick tappable pills to jump between Standar & customized days
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DayQuickPill(
                        label = "Standar",
                        selected = selectedDayKey == null,
                        highlighted = false,
                        onClick = {
                            selectedDayKey = null
                            inlineFeedbackMessage = null
                        },
                        testTag = "bell_day_pill_default"
                    )
                    ScheduleDay.entries.forEach { d ->
                        val isCustom = d.isoDay in dayOverrideDrafts
                        DayQuickPill(
                            label = if (isCustom) "${d.shortLabel} ★" else d.shortLabel,
                            selected = selectedDayKey == d.isoDay,
                            highlighted = isCustom,
                            onClick = {
                                selectedDayKey = d.isoDay
                                inlineFeedbackMessage = null
                            },
                            testTag = "bell_day_pill_${d.isoDay}"
                        )
                    }
                }

                // Custom override toggle when a specific day is chosen
                if (selectedDayEnum != null && selectedDayKey != null) {
                    val dayKey = selectedDayKey!!
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Gunakan Jam Khusus Hari ${selectedDayEnum.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (isDayCustomActive) {
                                            "Hari ${selectedDayEnum.label} memakai pengaturan jam tersendiri."
                                        } else {
                                            "Saat ini mengikuti Standar (${defaultDraft.maxPeriods} jam). Aktifkan untuk membedakan hari ${selectedDayEnum.label}."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = isDayCustomActive,
                                    onCheckedChange = { enableCustom ->
                                        if (enableCustom) {
                                            dayOverrideDrafts = dayOverrideDrafts + (dayKey to defaultDraft)
                                            inlineFeedbackMessage = "Mode khusus hari ${selectedDayEnum.label} aktif (disalin dari Standar)."
                                        } else {
                                            dayOverrideDrafts = dayOverrideDrafts - dayKey
                                            inlineFeedbackMessage = "Hari ${selectedDayEnum.label} kini mengikuti Pengaturan Standar."
                                        }
                                    },
                                    modifier = Modifier.testTag("bell_day_custom_toggle")
                                )
                            }

                            // Helpful 1-tap presets for Monday (Apel) and Friday (Sholat Jumat)
                            if (dayKey == ScheduleDay.SENIN.isoDay || dayKey == ScheduleDay.JUMAT.isoDay) {
                                val presetLabel = if (dayKey == ScheduleDay.SENIN.isoDay) {
                                    "Template Senin (Apel 07:00–07:45, Jam 1 mundur)"
                                } else {
                                    "Template Jumat (Maks. Jam 9, Istirahat 2 Sholat Jumat)"
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val preset = if (dayKey == ScheduleDay.SENIN.isoDay) {
                                            DayBellSchedule.mondayApelPreset()
                                        } else {
                                            DayBellSchedule.fridaySholatJumatPreset()
                                        }
                                        dayOverrideDrafts = dayOverrideDrafts + (
                                            dayKey to EditableDayBellDraft.fromDaySchedule(preset, isCustomized = true)
                                        )
                                        inlineFeedbackMessage = if (dayKey == ScheduleDay.SENIN.isoDay) {
                                            "Template Senin diterapkan: Apel 07:00–07:45, Jam ke-1 mulai 07:45."
                                        } else {
                                            "Template Jumat diterapkan: Maks. Jam ke-9, Istirahat 2 Sholat Jumat 11:15–12:45 (90 menit)."
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("bell_day_preset_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = presetLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            if (isDayCustomActive) {
                                OutlinedButton(
                                    onClick = {
                                        dayOverrideDrafts = dayOverrideDrafts + (dayKey to defaultDraft)
                                        inlineFeedbackMessage = "Pengaturan hari ${selectedDayEnum.label} disalin ulang dari Standar."
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("bell_day_copy_from_default")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Salin Ulang dari Pengaturan Standar", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // If a specific day is selected and NOT customized, display clear inherited summary instead of editing Standar accidentally
        if (selectedDayEnum != null && !isDayCustomActive) {
            val stdSchedule = defaultDraft.toDayBellSchedule()
            val stdPeriods = stdSchedule.activePeriods
            val stdBreaks = stdSchedule.activeBreaks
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ringkasan Jam Hari ${selectedDayEnum.label} (Mengikuti Standar)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            append(if (stdSchedule.includePeriodZero) "Jam ke-0 s.d. " else "Jam ke-1 s.d. ")
                            append("Jam ke-${stdSchedule.safeMaxPeriods}")
                            val first = stdPeriods.firstOrNull()?.formattedStart
                            val last = stdPeriods.lastOrNull()?.formattedEnd
                            if (first != null && last != null) {
                                append(" ($first – $last)")
                            }
                        },
                        style = MonoScoreSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (stdBreaks.isNotEmpty()) {
                        stdBreaks.forEach { brk ->
                            Text(
                                text = "• ${brk.label}: ${brk.formattedRange} (${brk.formattedDuration}, setelah Jam ke-${brk.afterPeriod})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "Aktifkan sakelar \"Gunakan Jam Khusus Hari ${selectedDayEnum.label}\" di atas jika jam masuk, istirahat, atau jumlah jam pada hari ini berbeda.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            val editingScopeLabel = selectedDayEnum?.let { "Hari ${it.label}" } ?: "Standar"

            // 1. Dropdown "Jam ke" dengan pilihan 1, 2, 3, ..., 11
            FilterDropdown(
                label = "Jam ke ($editingScopeLabel)",
                options = periodCountOptions,
                selectedOption = maxPeriods,
                optionLabel = { count -> "$count" },
                onOptionSelected = { selected ->
                    updateActiveDraft { it.copy(maxPeriods = selected) }
                    inlineFeedbackMessage = null
                },
                leadingIcon = Icons.Filled.Schedule,
                testTag = "bell_max_periods_dropdown"
            )

            // Toggle Jam ke-0
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aktifkan Jam ke-0",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Untuk kegiatan upacara, apel pagi, pembiasaan, atau perwalian sebelum Jam ke-1.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = includePeriodZero,
                        onCheckedChange = { enabled ->
                            updateActiveDraft { it.copy(includePeriodZero = enabled) }
                            inlineFeedbackMessage = null
                        },
                        modifier = Modifier.testTag("bell_toggle_period_zero")
                    )
                }
            }

            // 2. Pengaturan Waktu Istirahat (2 Kali: Istirahat 1 & Istirahat 2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.FreeBreakfast,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Pengaturan Istirahat (2 Kali)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Atur posisi dan waktu Istirahat 1 & Istirahat 2 ($editingScopeLabel); durasi otomatis terhitung.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                editableBreaks.forEachIndexed { idx, item ->
                    val brk = item.slot
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (item.enabled) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                item.enabled && !brk.isTimeRangeValid -> MaterialTheme.colorScheme.error
                                item.enabled -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                                else -> MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bell_break_card_$idx")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Istirahat ${idx + 1}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (item.enabled) {
                                        DurationBadge(
                                            text = brk.formattedDuration,
                                            isValid = brk.isTimeRangeValid
                                        )
                                    }
                                }
                                Switch(
                                    checked = item.enabled,
                                    onCheckedChange = { checked ->
                                        updateActiveDraft { draft ->
                                            val next = draft.editableBreaks.toMutableList().apply {
                                                this[idx] = item.copy(enabled = checked)
                                            }
                                            draft.copy(editableBreaks = next)
                                        }
                                        inlineFeedbackMessage = null
                                    },
                                    modifier = Modifier.testTag("bell_break_switch_$idx")
                                )
                            }

                            if (item.enabled) {
                                OutlinedTextField(
                                    value = brk.label,
                                    onValueChange = { newLabel ->
                                        val clean = newLabel.replace("|", "").replace(";", "").replace(",", "").take(30)
                                        updateActiveDraft { draft ->
                                            val next = draft.editableBreaks.toMutableList().apply {
                                                this[idx] = item.copy(slot = brk.copy(label = clean))
                                            }
                                            draft.copy(editableBreaks = next)
                                        }
                                    },
                                    label = { Text("Nama Istirahat ${idx + 1}") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bell_break_label_$idx")
                                )

                                if (afterPeriodOptions.isNotEmpty()) {
                                    val safeAfter = if (brk.afterPeriod in afterPeriodOptions) {
                                        brk.afterPeriod
                                    } else {
                                        afterPeriodOptions.last()
                                    }
                                    FilterDropdown(
                                        label = "Posisi Istirahat ${idx + 1}",
                                        options = afterPeriodOptions,
                                        selectedOption = safeAfter,
                                        optionLabel = { p -> "Setelah Jam ke-$p (Sebelum Jam ke-${p + 1})" },
                                        onOptionSelected = { newAfter ->
                                            updateActiveDraft { draft ->
                                                val next = draft.editableBreaks.toMutableList().apply {
                                                    this[idx] = item.copy(slot = brk.copy(afterPeriod = newAfter))
                                                }
                                                draft.copy(editableBreaks = next)
                                            }
                                            inlineFeedbackMessage = null
                                        },
                                        testTag = "bell_break_after_dropdown_$idx"
                                    )
                                } else {
                                    Text(
                                        text = "Pilih Jam ke lebih dari 1 agar posisi istirahat berada di antara jam pelajaran.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TimeChipButton(
                                        label = "Dari Pukul",
                                        timeText = brk.formattedStart,
                                        onClick = {
                                            activeTimePicker = BellTimePickerTarget.BreakStart(
                                                index = idx,
                                                label = brk.label.ifBlank { "Istirahat ${idx + 1}" },
                                                initialHour = brk.startHour,
                                                initialMinute = brk.startMinute
                                            )
                                        },
                                        testTag = "bell_break_start_$idx",
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "s.d.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TimeChipButton(
                                        label = "Sampai Pukul",
                                        timeText = brk.formattedEnd,
                                        onClick = {
                                            activeTimePicker = BellTimePickerTarget.BreakEnd(
                                                index = idx,
                                                label = brk.label.ifBlank { "Istirahat ${idx + 1}" },
                                                initialHour = brk.endHour,
                                                initialMinute = brk.endMinute
                                            )
                                        },
                                        testTag = "bell_break_end_$idx",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Isi Jam Secara Berurutan Otomatis (memperhatikan Istirahat 1 & Istirahat 2)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(role = Role.Button) { showAutoHelper = !showAutoHelper }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("bell_auto_helper_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Isi Jam Secara Berurutan Otomatis",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Icon(
                            imageVector = if (showAutoHelper) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (showAutoHelper) "Tutup" else "Buka",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }

                    AnimatedVisibility(visible = showAutoHelper) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val activeBreakInfo = editableBreaks.mapIndexedNotNull { idx, item ->
                                if (!item.enabled) return@mapIndexedNotNull null
                                val effectiveAfter = if (afterPeriodOptions.isNotEmpty()) {
                                    if (item.slot.afterPeriod in afterPeriodOptions) item.slot.afterPeriod
                                    else afterPeriodOptions.last()
                                } else {
                                    item.slot.afterPeriod
                                }
                                val name = item.slot.label.ifBlank { "Istirahat ${idx + 1}" }
                                "$name (setelah Jam ke-$effectiveAfter, ${item.slot.durationMinutes} mnt)"
                            }
                            Text(
                                text = if (activeBreakInfo.isNotEmpty()) {
                                    "Otomatis menyusun Jam ke-1 s.d. $maxPeriods ($editingScopeLabel) dengan menyisipkan: ${activeBreakInfo.joinToString(" & ")}."
                                } else {
                                    "Otomatis menyusun Jam ke-1 s.d. $maxPeriods ($editingScopeLabel) secara berurutan tanpa jeda istirahat."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.9f)
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TimeChipButton(
                                    label = "Mulai Jam ke-1",
                                    timeText = String.format(
                                        Locale.US,
                                        "%02d:%02d",
                                        activeDraft.autoStartHour,
                                        activeDraft.autoStartMinute
                                    ),
                                    onClick = {
                                        activeTimePicker = BellTimePickerTarget.AutoStart(
                                            activeDraft.autoStartHour,
                                            activeDraft.autoStartMinute
                                        )
                                    },
                                    testTag = "bell_auto_start_time",
                                    modifier = Modifier.weight(1f)
                                )
                                FilterDropdown(
                                    label = "Durasi / Jam",
                                    options = durationOptions,
                                    selectedOption = activeDraft.autoDurationMinutes,
                                    optionLabel = { "$it menit" },
                                    onOptionSelected = { dur ->
                                        updateActiveDraft { it.copy(autoDurationMinutes = dur) }
                                    },
                                    testTag = "bell_auto_duration_dropdown",
                                    modifier = Modifier.weight(1.1f)
                                )
                            }

                            FilledTonalButton(
                                onClick = {
                                    val enabledIndices = mutableListOf<Int>()
                                    val normalizedActiveBreaks = mutableListOf<BreakTimeSlot>()
                                    editableBreaks.forEachIndexed { idx, item ->
                                        if (item.enabled) {
                                            val effectiveAfter = when {
                                                afterPeriodOptions.isEmpty() -> item.slot.afterPeriod
                                                item.slot.afterPeriod in afterPeriodOptions -> item.slot.afterPeriod
                                                else -> afterPeriodOptions.last()
                                            }
                                            enabledIndices.add(idx)
                                            normalizedActiveBreaks.add(item.slot.copy(afterPeriod = effectiveAfter))
                                        }
                                    }

                                    val zeroSlot = periodSlots.firstOrNull { it.periodNumber == 0 }
                                        ?: BellScheduleConfig.defaultPeriodZero()
                                    val (genPeriods, genBreaks) = BellScheduleConfig.generateAutoPeriods(
                                        firstStartHour = activeDraft.autoStartHour,
                                        firstStartMinute = activeDraft.autoStartMinute,
                                        durationMinutes = activeDraft.autoDurationMinutes,
                                        totalPeriods = BellScheduleConfig.MAX_ALLOWED_PERIODS,
                                        breaks = normalizedActiveBreaks,
                                        periodZero = if (includePeriodZero) zeroSlot else null
                                    )

                                    val nextEditable = editableBreaks.toMutableList()
                                    enabledIndices.forEachIndexed { pos, origIdx ->
                                        if (pos < genBreaks.size) {
                                            nextEditable[origIdx] = nextEditable[origIdx].copy(slot = genBreaks[pos])
                                        }
                                    }

                                    updateActiveDraft { draft ->
                                        draft.copy(
                                            periodSlots = listOf(zeroSlot) + genPeriods,
                                            editableBreaks = nextEditable
                                        )
                                    }

                                    val firstGen = genPeriods.firstOrNull()?.formattedStart ?: ""
                                    val lastGen = genPeriods.getOrNull(maxPeriods - 1)?.formattedEnd ?: ""
                                    val breaksText = genBreaks.joinToString(" • ") {
                                        "${it.label.ifBlank { "Istirahat" }} ${it.formattedRange}"
                                    }
                                    inlineFeedbackMessage = buildString {
                                        append("Berhasil disusun ($editingScopeLabel): Jam ke-1 s.d. $maxPeriods ($firstGen – $lastGen, ${activeDraft.autoDurationMinutes} mnt/jam)")
                                        if (breaksText.isNotBlank()) {
                                            append(" • $breaksText")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("bell_auto_generate_button")
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Terapkan Susunan Otomatis")
                            }

                            inlineFeedbackMessage?.let { feedback ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("bell_auto_feedback_banner")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = feedback,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // 4. Rincian Jam Pelajaran: Jam ke-0 (jika aktif) + Jam ke-1 s.d. maxPeriods (maks. 11)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val rangeTitle = if (includePeriodZero) "Jam ke-0 s.d. Jam ke-$maxPeriods" else "Jam ke-1 s.d. Jam ke-$maxPeriods"
                Text(
                    text = "Pengaturan Pukul & Durasi — $editingScopeLabel ($rangeTitle)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Pilih pukul mulai dan selesai pada setiap jam ke-; durasi dihitung otomatis.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val visibleNumbers = (if (includePeriodZero) listOf(0) else emptyList()) + (1..maxPeriods).toList()
                val slotsByNum = periodSlots.associateBy { it.periodNumber }

                visibleNumbers.forEach { num ->
                    val slot = slotsByNum[num]
                        ?: if (num == 0) BellScheduleConfig.defaultPeriodZero() else PeriodTimeSlot(num, 7, 0, 7, 45)
                    val isZero = num == 0

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isZero) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            1.dp,
                            if (!slot.isTimeRangeValid) MaterialTheme.colorScheme.error
                            else if (isZero) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bell_period_row_$num")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isZero) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = if (isZero) "Jam ke-0 (Apel/Pembiasaan)" else "Jam ke-$num",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isZero) MaterialTheme.colorScheme.onSecondaryContainer
                                        else MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                DurationBadge(
                                    text = slot.formattedDuration,
                                    isValid = slot.isTimeRangeValid,
                                    testTag = "bell_period_duration_$num"
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TimeChipButton(
                                    label = "Dari Pukul",
                                    timeText = slot.formattedStart,
                                    onClick = {
                                        activeTimePicker = BellTimePickerTarget.PeriodStart(
                                            periodNumber = num,
                                            initialHour = slot.startHour,
                                            initialMinute = slot.startMinute
                                        )
                                    },
                                    testTag = "bell_period_start_$num",
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "s.d.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TimeChipButton(
                                    label = "Sampai Pukul",
                                    timeText = slot.formattedEnd,
                                    onClick = {
                                        activeTimePicker = BellTimePickerTarget.PeriodEnd(
                                            periodNumber = num,
                                            initialHour = slot.endHour,
                                            initialMinute = slot.endMinute
                                        )
                                    },
                                    testTag = "bell_period_end_$num",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Interleaved Break Banner right after this period if configured
                    val breaksAfterThis = editableBreaks
                        .filter { item ->
                            if (!item.enabled || afterPeriodOptions.isEmpty()) return@filter false
                            val effectiveAfter = if (item.slot.afterPeriod in afterPeriodOptions) {
                                item.slot.afterPeriod
                            } else {
                                afterPeriodOptions.last()
                            }
                            effectiveAfter == num && num < maxPeriods
                        }
                        .map { it.slot }
                    breaksAfterThis.forEach { brk ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.FreeBreakfast,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = brk.label.ifBlank { "Istirahat" },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${brk.formattedRange} • ${brk.formattedDuration}",
                                    style = MonoScoreSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }

        // Save / Cancel Actions (saves Standar + all customized days together)
        val customDayCount = dayOverrideDrafts.size
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (onDismiss != null) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Batal")
                }
            }
            Button(
                onClick = {
                    val defaultError = defaultDraft.validate("Standar")
                    if (defaultError != null) {
                        inlineFeedbackMessage = defaultError
                        onShowMessage(defaultError)
                        return@Button
                    }
                    for ((dayNum, draft) in dayOverrideDrafts.entries.sortedBy { it.key }) {
                        val err = draft.validate(ScheduleDay.fromIsoDay(dayNum).label)
                        if (err != null) {
                            selectedDayKey = dayNum
                            inlineFeedbackMessage = err
                            onShowMessage(err)
                            return@Button
                        }
                    }

                    val stdDay = defaultDraft.toDayBellSchedule()
                    val overridesMap = dayOverrideDrafts.mapValues { (_, d) -> d.toDayBellSchedule() }
                    onSave(
                        BellScheduleConfig(
                            maxPeriods = stdDay.safeMaxPeriods,
                            includePeriodZero = stdDay.includePeriodZero,
                            periods = stdDay.periods,
                            breaks = stdDay.breaks,
                            dayOverrides = overridesMap,
                            isCustomized = true
                        )
                    )
                    inlineFeedbackMessage = if (overridesMap.isEmpty()) {
                        "Pengaturan jam standar berhasil disimpan."
                    } else {
                        val dayNames = overridesMap.keys.sorted().joinToString(", ") { ScheduleDay.fromIsoDay(it).label }
                        "Pengaturan jam standar + khusus hari $dayNames berhasil disimpan."
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(if (onDismiss != null) 2f else 1f)
                    .height(50.dp)
                    .testTag("bell_settings_save_button")
            ) {
                Text(
                    text = if (customDayCount > 0) {
                        "Simpan Pengaturan Jam ($customDayCount Hari Khusus)"
                    } else {
                        "Simpan Pengaturan Jam"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }

    // Shared TimePicker Dialog
    activeTimePicker?.let { target ->
        val pickerState = rememberTimePickerState(
            initialHour = target.initialHour.coerceIn(0, 23),
            initialMinute = target.initialMinute.coerceIn(0, 59),
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { activeTimePicker = null },
            title = { Text(target.title) },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val h = pickerState.hour
                        val m = pickerState.minute
                        when (target) {
                            is BellTimePickerTarget.AutoStart -> {
                                updateActiveDraft { it.copy(autoStartHour = h, autoStartMinute = m) }
                            }

                            is BellTimePickerTarget.PeriodStart -> {
                                updateActiveDraft { draft ->
                                    val nextSlots = draft.periodSlots.map { slot ->
                                        if (slot.periodNumber == target.periodNumber) {
                                            val startTot = h * 60 + m
                                            val endTot = slot.endHour * 60 + slot.endMinute
                                            if (endTot <= startTot) {
                                                val fallbackStep = if (target.periodNumber == 0) 15 else draft.autoDurationMinutes
                                                val bumped = (startTot + fallbackStep).coerceAtMost(23 * 60 + 59)
                                                slot.copy(
                                                    startHour = h,
                                                    startMinute = m,
                                                    endHour = bumped / 60,
                                                    endMinute = bumped % 60
                                                )
                                            } else {
                                                slot.copy(startHour = h, startMinute = m)
                                            }
                                        } else slot
                                    }
                                    draft.copy(periodSlots = nextSlots)
                                }
                            }

                            is BellTimePickerTarget.PeriodEnd -> {
                                updateActiveDraft { draft ->
                                    val nextSlots = draft.periodSlots.map { slot ->
                                        if (slot.periodNumber == target.periodNumber) {
                                            slot.copy(endHour = h, endMinute = m)
                                        } else slot
                                    }
                                    draft.copy(periodSlots = nextSlots)
                                }
                            }

                            is BellTimePickerTarget.BreakStart -> {
                                updateActiveDraft { draft ->
                                    val nextBreaks = draft.editableBreaks.mapIndexed { idx, item ->
                                        if (idx == target.index) {
                                            val brk = item.slot
                                            val startTot = h * 60 + m
                                            val endTot = brk.endHour * 60 + brk.endMinute
                                            val updatedSlot = if (endTot <= startTot) {
                                                val bumped = (startTot + 15).coerceAtMost(23 * 60 + 59)
                                                brk.copy(
                                                    startHour = h,
                                                    startMinute = m,
                                                    endHour = bumped / 60,
                                                    endMinute = bumped % 60
                                                )
                                            } else {
                                                brk.copy(startHour = h, startMinute = m)
                                            }
                                            item.copy(slot = updatedSlot)
                                        } else item
                                    }
                                    draft.copy(editableBreaks = nextBreaks)
                                }
                            }

                            is BellTimePickerTarget.BreakEnd -> {
                                updateActiveDraft { draft ->
                                    val nextBreaks = draft.editableBreaks.mapIndexed { idx, item ->
                                        if (idx == target.index) {
                                            item.copy(slot = item.slot.copy(endHour = h, endMinute = m))
                                        } else item
                                    }
                                    draft.copy(editableBreaks = nextBreaks)
                                }
                            }
                        }
                        inlineFeedbackMessage = null
                        activeTimePicker = null
                    },
                    modifier = Modifier.testTag("bell_time_picker_confirm")
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { activeTimePicker = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun DayQuickPill(
    label: String,
    selected: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = when {
            selected -> MaterialTheme.colorScheme.primary
            highlighted -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            when {
                selected -> MaterialTheme.colorScheme.primary
                highlighted -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected || highlighted) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    selected -> MaterialTheme.colorScheme.onPrimary
                    highlighted -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DurationBadge(
    text: String,
    isValid: Boolean,
    testTag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (isValid) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
        modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Timer,
                contentDescription = null,
                tint = if (isValid) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MonoScoreSmall,
                fontWeight = FontWeight.Bold,
                color = if (isValid) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun TimeChipButton(
    label: String,
    timeText: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = timeText,
                    style = MonoScoreSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Icon(
                imageVector = Icons.Filled.AccessTime,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
