package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AttendanceStatus
import com.example.data.JournalAttendanceSummary
import com.example.data.JournalPhotoCodec
import com.example.data.JournalPrefillDraft
import com.example.data.PdfPaperSize
import com.example.data.ScheduleDay
import com.example.data.TeacherJournal
import com.example.data.TeachingSchedule
import com.example.ui.GradebookSnapshot
import com.example.ui.components.FilterDropdown
import com.example.ui.theme.MonoScoreSmall
import kotlinx.coroutines.launch

private const val CUSTOM_CLASS_OPTION = "__CUSTOM_CLASS__"

private enum class PhotoTargetSection { ACTIVITY, NOTES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalFormSheet(
    snapshot: GradebookSnapshot,
    initialJournal: TeacherJournal?,
    availableClasses: List<String>,
    defaultClassName: String,
    prefillDraft: JournalPrefillDraft? = null,
    onDismiss: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSave: (
        dateMillis: Long,
        className: String,
        lessonHour: String,
        material: String,
        activity: String,
        activityPhotos: List<String>,
        notes: String,
        notesPhotos: List<String>
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initialDateMillis = remember {
        initialJournal?.dateMillis?.takeIf { it > 0L }
            ?: prefillDraft?.dateMillis?.takeIf { it > 0L }
            ?: System.currentTimeMillis()
    }
    var dateMillis by remember { mutableLongStateOf(initialDateMillis) }
    var showDatePicker by remember { mutableStateOf(false) }

    val initialAutoSchedule = remember(initialDateMillis, snapshot.schedules, snapshot.journals) {
        if (initialJournal == null && prefillDraft == null) {
            val slots = snapshot.schedulesForDate(initialDateMillis)
            slots.firstOrNull { !snapshot.isJournalFilledForSchedule(it, initialDateMillis) }
                ?: slots.firstOrNull()
        } else {
            null
        }
    }

    val initialClass = initialJournal?.className.orEmpty()
        .ifBlank { prefillDraft?.className.orEmpty() }
        .ifBlank { initialAutoSchedule?.className.orEmpty() }
        .ifBlank { defaultClassName }
    val classOptions = remember(availableClasses) {
        if (availableClasses.isEmpty()) emptyList()
        else availableClasses + CUSTOM_CLASS_OPTION
    }
    val matchedInitialAvailable = remember(availableClasses, initialClass) {
        availableClasses.firstOrNull { it.equals(initialClass, ignoreCase = true) }
    }
    var selectedClassOption by remember {
        mutableStateOf(
            when {
                availableClasses.isEmpty() -> CUSTOM_CLASS_OPTION
                matchedInitialAvailable != null -> matchedInitialAvailable
                initialClass.isNotBlank() -> CUSTOM_CLASS_OPTION
                else -> availableClasses.first()
            }
        )
    }
    var customClassText by remember { mutableStateOf(initialClass) }

    var lessonHour by remember {
        mutableStateOf(
            initialJournal?.lessonHour
                ?: prefillDraft?.lessonHour?.takeIf { it.isNotBlank() }
                ?: initialAutoSchedule?.formattedPeriodLabel?.takeIf { it.isNotBlank() }
                ?: "1–2"
        )
    }
    var showHourPresets by remember { mutableStateOf(false) }
    var material by remember {
        mutableStateOf(
            initialJournal?.material
                ?: prefillDraft?.materialHint?.takeIf { it.isNotBlank() }
                ?: ""
        )
    }
    var activity by remember { mutableStateOf(initialJournal?.activity ?: "") }
    var notes by remember { mutableStateOf(initialJournal?.notes ?: "") }
    var showValidationError by remember { mutableStateOf(false) }
    var showUnscheduledWarningDialog by remember { mutableStateOf(false) }

    val selectedDay = remember(dateMillis) { ScheduleDay.fromDateMillis(dateMillis) }
    val daySchedules = remember(snapshot.schedules, dateMillis) {
        snapshot.schedulesForDate(dateMillis)
    }

    val applyScheduleSlot: (TeachingSchedule) -> Unit = { slot ->
        val matchedOpt = availableClasses.firstOrNull { it.equals(slot.className, ignoreCase = true) }
        if (matchedOpt != null) {
            selectedClassOption = matchedOpt
        } else {
            selectedClassOption = CUSTOM_CLASS_OPTION
            customClassText = slot.className
        }
        lessonHour = slot.formattedPeriodLabel
        showValidationError = false
    }

    val activityPhotos = remember {
        mutableStateListOf<String>().apply {
            addAll(initialJournal?.activityPhotos.orEmpty())
        }
    }
    val notesPhotos = remember {
        mutableStateListOf<String>().apply {
            addAll(initialJournal?.notesPhotos.orEmpty())
        }
    }

    var activePhotoTarget by remember { mutableStateOf(PhotoTargetSection.ACTIVITY) }
    var isEncodingPhoto by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    val addEncodedPhoto: (PhotoTargetSection, String) -> Unit = { target, encoded ->
        val list = if (target == PhotoTargetSection.ACTIVITY) activityPhotos else notesPhotos
        if (list.size < JournalPhotoCodec.MAX_PHOTOS_PER_SECTION) {
            list.add(encoded)
        } else {
            onShowMessage("Maksimal ${JournalPhotoCodec.MAX_PHOTOS_PER_SECTION} foto per bagian.")
        }
    }

    // Zero-permission Android Photo Picker (Google Play compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val target = activePhotoTarget
            scope.launch {
                isEncodingPhoto = true
                JournalPhotoCodec.encodeUriToBase64(context, uri)
                    .onSuccess { encoded -> addEncodedPhoto(target, encoded) }
                    .onFailure { err ->
                        onShowMessage(err.localizedMessage ?: "Gagal memproses foto dari galeri.")
                    }
                isEncodingPhoto = false
            }
        }
    }

    // Direct camera snapshot (zero-permission system camera intent)
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val target = activePhotoTarget
            scope.launch {
                isEncodingPhoto = true
                JournalPhotoCodec.encodeBitmapToBase64(bitmap)
                    .onSuccess { encoded -> addEncodedPhoto(target, encoded) }
                    .onFailure { err ->
                        onShowMessage(err.localizedMessage ?: "Gagal memproses foto kamera.")
                    }
                isEncodingPhoto = false
            }
        }
    }

    val resolvedClassName = if (selectedClassOption == CUSTOM_CLASS_OPTION || availableClasses.isEmpty()) {
        customClassText.trim()
    } else {
        selectedClassOption.trim()
    }

    val holidayMatch = remember(snapshot.holidayConfig, dateMillis) {
        snapshot.holidayConfig.matchForDate(dateMillis)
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
                text = if (initialJournal == null) "Isi Jurnal Guru" else "Ubah Jurnal Guru",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // 1. Hari / Tanggal selector
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) { showDatePicker = true }
                    .testTag("journal_date_picker_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hari / Tanggal *",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = JournalPhotoCodec.formatFullDate(dateMillis),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Ubah",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 1a. Peringatan Hari Libur (tetap bisa mengisi jurnal mis. Upacara 17 Agustus)
            if (holidayMatch != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_form_holiday_warning_banner")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EventBusy,
                                contentDescription = "Peringatan hari libur",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Peringatan Hari Libur • ${holidayMatch.categoryBadge}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Text(
                            text = "${holidayMatch.detailLine}. Anda tetap dapat mengisi & menyimpan jurnal untuk mencatat kegiatan khusus (mis. upacara 17 Agustus).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        val suggestedTitle = holidayMatch.suggestedJournalTitle
                        if (suggestedTitle != null && !material.equals(suggestedTitle, ignoreCase = true)) {
                            TextButton(
                                onClick = {
                                    material = suggestedTitle
                                    showValidationError = false
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("journal_prefill_holiday_material")
                            ) {
                                Text(
                                    text = "Gunakan \"$suggestedTitle\" sebagai Materi/Kegiatan",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 1b. Sinkronisasi Jadwal Mengajar untuk hari terpilih
            if (snapshot.schedules.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (daySchedules.isNotEmpty()) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    border = BorderStroke(
                        1.dp,
                        if (daySchedules.isNotEmpty()) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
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
                                text = if (daySchedules.isNotEmpty()) {
                                    "Sinkron Jadwal Hari ${selectedDay.label} (${daySchedules.size} sesi)"
                                } else {
                                    "Tidak ada jadwal mengajar pada hari ${selectedDay.label}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (daySchedules.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                itemsIndexed(daySchedules, key = { _, s -> s.id }) { _, slot ->
                                    val isCurrentSlot = slot.className.equals(resolvedClassName, ignoreCase = true) &&
                                        slot.formattedPeriodLabel.equals(lessonHour.trim(), ignoreCase = true)
                                    val isFilled = snapshot.isJournalFilledForSchedule(slot, dateMillis)
                                    val clockRange = slot.clockRangeText(snapshot.bellSchedule)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isCurrentSlot) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        },
                                        border = BorderStroke(
                                            width = if (isCurrentSlot) 1.5.dp else 1.dp,
                                            color = if (isCurrentSlot) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant
                                            }
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(role = Role.Button) { applyScheduleSlot(slot) }
                                            .testTag("journal_schedule_slot_${slot.id}")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "${slot.className} • Jam ${slot.formattedPeriodLabel}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isCurrentSlot) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                                if (isFilled) {
                                                    Icon(
                                                        imageVector = Icons.Filled.CheckCircle,
                                                        contentDescription = "Sudah diisi",
                                                        tint = MaterialTheme.colorScheme.secondary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            }
                                            val subText = listOfNotNull(
                                                slot.subject.takeIf { it.isNotBlank() },
                                                clockRange.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (subText.isNotBlank()) {
                                                Text(
                                                    text = subText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isCurrentSlot) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Kelas selector (Dropdown + custom fallback)
            if (classOptions.isNotEmpty()) {
                FilterDropdown(
                    label = "Kelas *",
                    options = classOptions,
                    selectedOption = selectedClassOption,
                    optionLabel = { opt ->
                        if (opt == CUSTOM_CLASS_OPTION) {
                            "Ketik Kelas Lainnya..."
                        } else {
                            val slotsForOpt = snapshot.schedulesForDateAndClass(dateMillis, opt)
                            if (slotsForOpt.isNotEmpty()) {
                                "$opt • Jadwal ${selectedDay.label} (Jam ${slotsForOpt.first().formattedPeriodLabel})"
                            } else {
                                opt
                            }
                        }
                    },
                    onOptionSelected = { chosen ->
                        selectedClassOption = chosen
                        if (chosen != CUSTOM_CLASS_OPTION) {
                            val matchingSlots = snapshot.schedulesForDateAndClass(dateMillis, chosen)
                            val targetSlot = matchingSlots.firstOrNull { !snapshot.isJournalFilledForSchedule(it, dateMillis) }
                                ?: matchingSlots.firstOrNull()
                            if (targetSlot != null) {
                                lessonHour = targetSlot.formattedPeriodLabel
                            }
                        }
                    },
                    leadingIcon = Icons.Filled.School,
                    testTag = "journal_form_class_dropdown"
                )
            }
            if (selectedClassOption == CUSTOM_CLASS_OPTION || availableClasses.isEmpty()) {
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
                        .testTag("journal_class_input")
                )
            }

            val classWarning = remember(snapshot, resolvedClassName, dateMillis) {
                snapshot.classWarningForDate(resolvedClassName, dateMillis)
            }
            if (classWarning != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_unscheduled_warning_banner")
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
                                text = "Peringatan Jadwal / Kelas",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = classWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            // 3. Jam ke- input with quick preset menu
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = lessonHour,
                    onValueChange = {
                        lessonHour = it.take(30)
                        showValidationError = false
                    },
                    label = { Text("Jam ke- *") },
                    placeholder = { Text("Contoh: 1–2, 3–4, atau 5") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { showHourPresets = true },
                            modifier = Modifier.testTag("journal_hour_presets_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = "Pilih preset jam pelajaran"
                            )
                        }
                    },
                    isError = showValidationError && lessonHour.isBlank(),
                    supportingText = if (showValidationError && lessonHour.isBlank()) {
                        { Text("Jam ke- wajib diisi") }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("journal_hour_input")
                )
                DropdownMenu(
                    expanded = showHourPresets,
                    onDismissRequest = { showHourPresets = false },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    listOf("1", "1–2", "2–3", "3–4", "5–6", "7–8", "9–10").forEach { preset ->
                        DropdownMenuItem(
                            text = { Text("Jam ke- $preset") },
                            onClick = {
                                lessonHour = preset
                                showHourPresets = false
                                showValidationError = false
                            }
                        )
                    }
                }
            }

            // 4. Materi
            OutlinedTextField(
                value = material,
                onValueChange = {
                    material = it.take(200)
                    showValidationError = false
                },
                label = { Text("Materi Pembelajaran *") },
                placeholder = { Text("Contoh: Bab 1 Hakikat Fisika & Pengukuran") },
                isError = showValidationError && material.isBlank(),
                supportingText = if (showValidationError && material.isBlank()) {
                    { Text("Materi wajib diisi") }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("journal_material_input")
            )

            // 5. Kegiatan + Foto Kegiatan
            JournalSectionWithPhotosEditor(
                sectionTitle = "Kegiatan Pembelajaran",
                fieldLabel = "Uraian Kegiatan",
                fieldPlaceholder = "Contoh: Diskusi kelompok, praktikum jangka sorong, dan presentasi hasil...",
                textValue = activity,
                onTextChange = { activity = it.take(1500) },
                photos = activityPhotos,
                isEncoding = isEncodingPhoto && activePhotoTarget == PhotoTargetSection.ACTIVITY,
                onPickFromGallery = {
                    activePhotoTarget = PhotoTargetSection.ACTIVITY
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onTakePhoto = {
                    activePhotoTarget = PhotoTargetSection.ACTIVITY
                    cameraLauncher.launch(null)
                },
                onRemovePhoto = { idx -> activityPhotos.removeAt(idx) },
                onPreviewPhoto = { base64 -> previewPhoto = "Foto Kegiatan" to base64 },
                testTagPrefix = "journal_activity"
            )

            // 6. Catatan + Foto Catatan
            JournalSectionWithPhotosEditor(
                sectionTitle = "Catatan Guru",
                fieldLabel = "Catatan / Refleksi (Opsional)",
                fieldPlaceholder = "Contoh: 2 siswa izin, kendala alat praktikum, tindak lanjut pertemuan berikutnya...",
                textValue = notes,
                onTextChange = { notes = it.take(1500) },
                photos = notesPhotos,
                isEncoding = isEncodingPhoto && activePhotoTarget == PhotoTargetSection.NOTES,
                onPickFromGallery = {
                    activePhotoTarget = PhotoTargetSection.NOTES
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onTakePhoto = {
                    activePhotoTarget = PhotoTargetSection.NOTES
                    cameraLauncher.launch(null)
                },
                onRemovePhoto = { idx -> notesPhotos.removeAt(idx) },
                onPreviewPhoto = { base64 -> previewPhoto = "Foto Catatan" to base64 },
                testTagPrefix = "journal_notes"
            )

            // Action Buttons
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
                        if (resolvedClassName.isBlank() || lessonHour.isBlank() || material.isBlank()) {
                            showValidationError = true
                            onShowMessage("Lengkapi Kelas, Jam ke-, dan Materi terlebih dahulu.")
                        } else if (
                            holidayMatch != null ||
                            snapshot.classWarningForDate(resolvedClassName, dateMillis) != null
                        ) {
                            showUnscheduledWarningDialog = true
                        } else {
                            onSave(
                                dateMillis,
                                resolvedClassName,
                                lessonHour.trim(),
                                material.trim(),
                                activity.trim(),
                                activityPhotos.toList(),
                                notes.trim(),
                                notesPhotos.toList()
                            )
                        }
                    },
                    enabled = !isEncodingPhoto,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .height(50.dp)
                        .testTag("journal_save_button")
                ) {
                    Text(if (initialJournal == null) "Simpan Jurnal" else "Simpan Perubahan")
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedMillis ->
                            dateMillis = pickedMillis
                            if (initialJournal == null) {
                                val nextSlots = snapshot.schedulesForDate(pickedMillis)
                                val bestSlot = nextSlots.firstOrNull { !snapshot.isJournalFilledForSchedule(it, pickedMillis) }
                                    ?: nextSlots.firstOrNull()
                                if (bestSlot != null) {
                                    applyScheduleSlot(bestSlot)
                                }
                            }
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("journal_date_confirm")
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

    if (showUnscheduledWarningDialog) {
        val classWarningText = snapshot.classWarningForDate(resolvedClassName, dateMillis)
        val hasHoliday = holidayMatch != null
        val hasClassWarning = classWarningText != null
        val dialogTitle = when {
            hasHoliday && hasClassWarning -> "Peringatan Hari Libur & Jadwal"
            hasHoliday -> "Peringatan Hari Libur"
            else -> "Peringatan Kelas Di Luar Jadwal"
        }
        val combinedBody = buildString {
            if (holidayMatch != null) {
                append("Tanggal ${JournalPhotoCodec.formatFullDate(dateMillis)} ditandai sebagai hari libur (${holidayMatch.detailLine}).")
            }
            if (classWarningText != null) {
                if (isNotEmpty()) append("\n\n")
                append(classWarningText)
            }
            append("\n\nApakah Anda tetap ingin menyimpan jurnal untuk kelas $resolvedClassName?")
        }
        AlertDialog(
            onDismissRequest = { showUnscheduledWarningDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text(dialogTitle) },
            text = { Text(combinedBody) },
            confirmButton = {
                Button(
                    onClick = {
                        showUnscheduledWarningDialog = false
                        onSave(
                            dateMillis,
                            resolvedClassName,
                            lessonHour.trim(),
                            material.trim(),
                            activity.trim(),
                            activityPhotos.toList(),
                            notes.trim(),
                            notesPhotos.toList()
                        )
                    },
                    modifier = Modifier.testTag("journal_confirm_unscheduled_save")
                ) {
                    Text("Tetap Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnscheduledWarningDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    previewPhoto?.let { (caption, base64) ->
        JournalPhotoLightboxDialog(
            caption = caption,
            base64Photo = base64,
            onDismiss = { previewPhoto = null }
        )
    }
}

@Composable
private fun JournalSectionWithPhotosEditor(
    sectionTitle: String,
    fieldLabel: String,
    fieldPlaceholder: String,
    textValue: String,
    onTextChange: (String) -> Unit,
    photos: List<String>,
    isEncoding: Boolean,
    onPickFromGallery: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemovePhoto: (Int) -> Unit,
    onPreviewPhoto: (String) -> Unit,
    testTagPrefix: String
) {
    val canAddMore = photos.size < JournalPhotoCodec.MAX_PHOTOS_PER_SECTION && !isEncoding

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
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
                Text(
                    text = sectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Foto ${photos.size}/${JournalPhotoCodec.MAX_PHOTOS_PER_SECTION}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedTextField(
                value = textValue,
                onValueChange = onTextChange,
                label = { Text(fieldLabel) },
                placeholder = { Text(fieldPlaceholder) },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onPickFromGallery,
                    enabled = canAddMore,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_gallery_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Foto Galeri", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onTakePhoto,
                    enabled = canAddMore,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("${testTagPrefix}_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AddAPhoto,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kamera", maxLines = 1)
                }
            }

            if (isEncoding) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Memproses & mengompresi foto...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (photos.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(photos) { idx, base64 ->
                        EditablePhotoThumbnail(
                            base64Photo = base64,
                            contentDescription = "Lampiran foto ${idx + 1}",
                            onClick = { onPreviewPhoto(base64) },
                            onRemove = { onRemovePhoto(idx) },
                            testTag = "${testTagPrefix}_photo_$idx"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditablePhotoThumbnail(
    base64Photo: String,
    contentDescription: String,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    testTag: String
) {
    val imageBitmap = remember(base64Photo) {
        JournalPhotoCodec.decodeBase64ToImageBitmap(base64Photo)
    }
    Box(
        modifier = Modifier
            .size(96.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .minimumInteractiveComponentSize()
                .size(26.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.error)
                .clickable(role = Role.Button, onClick = onRemove)
                .testTag("${testTag}_remove")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Hapus foto",
                tint = MaterialTheme.colorScheme.onError,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalDetailSheet(
    journal: TeacherJournal,
    attendanceSummary: JournalAttendanceSummary,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenAttendance: () -> Unit,
    onPrintPdf: () -> Unit
) {
    var lightboxPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = journal.className,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "Jam ke- ${journal.lessonHour}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = JournalPhotoCodec.formatFullDate(journal.dateMillis),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = journal.material,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            HorizontalDivider()

            // Kegiatan section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Kegiatan Pembelajaran",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = journal.activity.ifBlank { "Tidak ada uraian kegiatan." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (journal.activity.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface
                )
                if (journal.activityPhotos.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(journal.activityPhotos) { idx, base64 ->
                            JournalReadOnlyPhotoThumb(
                                base64Photo = base64,
                                contentDescription = "Foto kegiatan ${idx + 1}",
                                onClick = { lightboxPhoto = "Foto Kegiatan (${idx + 1})" to base64 }
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // Synced Attendance Summary section
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Sync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = "Rekap Absensi Tersinkron",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (attendanceSummary.hasData) {
                                        "${attendanceSummary.recordedCount}/${attendanceSummary.totalStudents} siswa tercatat"
                                    } else {
                                        "Belum ada absensi untuk kelas & tanggal ini"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = onOpenAttendance,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("journal_detail_open_attendance")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FactCheck,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (attendanceSummary.hasData) "Ubah" else "Isi")
                        }
                    }

                    if (attendanceSummary.hasData) {
                        val metrics = listOf(
                            AttendanceStatus.HADIR to attendanceSummary.hadirCount,
                            AttendanceStatus.TERLAMBAT to attendanceSummary.terlambatCount,
                            AttendanceStatus.IZIN to attendanceSummary.izinCount,
                            AttendanceStatus.SAKIT to attendanceSummary.sakitCount,
                            AttendanceStatus.ALPHA to attendanceSummary.alphaCount
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            metrics.forEach { (status, count) ->
                                val colors = attendanceColorsFor(status)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.container,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 3.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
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
                        }

                        if (attendanceSummary.highlightDetails.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "Rincian Ketidakhadiran / Catatan:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                attendanceSummary.highlightDetails.forEach { rec ->
                                    val noteSuffix = if (rec.notes.isNotBlank()) " — ${rec.notes}" else ""
                                    Text(
                                        text = "• ${rec.studentName} (${rec.statusEnum.label})$noteSuffix",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Catatan section
            if (journal.notes.isNotBlank() || journal.notesPhotos.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Catatan Guru",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    if (journal.notes.isNotBlank()) {
                        Text(
                            text = journal.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (journal.notesPhotos.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(journal.notesPhotos) { idx, base64 ->
                                JournalReadOnlyPhotoThumb(
                                    base64Photo = base64,
                                    contentDescription = "Foto catatan ${idx + 1}",
                                    onClick = { lightboxPhoto = "Foto Catatan (${idx + 1})" to base64 }
                                )
                            }
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onPrintPdf,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("journal_detail_print_pdf")
            ) {
                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cetak / Simpan PDF (A4 / F4)")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDelete,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Hapus")
                }
                Button(
                    onClick = onEdit,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ubah Jurnal")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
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
fun JournalPdfExportDialog(
    journalCount: Int,
    scopeLabel: String,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onPrint: (PdfPaperSize) -> Unit,
    onSavePdf: (PdfPaperSize) -> Unit
) {
    var selectedPaper by remember { mutableStateOf(PdfPaperSize.A4) }

    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.Description,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Cetak / Ekspor PDF Jurnal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "$journalCount jurnal ($scopeLabel) akan dicetak lengkap bersama rekap absensi tersinkron (Hadir, Alpha, Izin, Sakit, Terlambat) & catatan siswa.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = "Pilih Ukuran Kertas",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                PdfPaperSize.entries.forEach { paper ->
                    val isSelected = selectedPaper == paper
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(role = Role.RadioButton) { selectedPaper = paper }
                            .testTag("pdf_paper_${paper.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = null
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = paper.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = paper.dimensionsLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Menyusun dokumen PDF...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSavePdf(selectedPaper) },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pdf_save_file_button")
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan PDF", maxLines = 1)
                    }
                    Button(
                        onClick = { onPrint(selectedPaper) },
                        enabled = !isExporting,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("pdf_print_button")
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cetak", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isExporting
            ) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun JournalReadOnlyPhotoThumb(
    base64Photo: String,
    contentDescription: String,
    sizeDp: Int = 112,
    onClick: () -> Unit
) {
    val imageBitmap = remember(base64Photo) {
        JournalPhotoCodec.decodeBase64ToImageBitmap(base64Photo)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun JournalPhotoLightboxDialog(
    caption: String,
    base64Photo: String,
    onDismiss: () -> Unit
) {
    val imageBitmap = remember(base64Photo) {
        JournalPhotoCodec.decodeBase64ToImageBitmap(base64Photo)
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = caption,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("lightbox_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Tutup foto",
                        tint = Color.White
                    )
                }
            }

            if (imageBitmap != null) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = caption,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
    }
}
