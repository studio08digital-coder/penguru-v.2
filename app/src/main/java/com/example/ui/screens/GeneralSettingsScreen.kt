package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.GeneralSettings
import com.example.data.HolidayConfig
import com.example.data.JournalPhotoCodec
import com.example.data.ParsedBackupPayload
import com.example.data.RestoreMode
import com.example.data.RestoreStats
import com.example.data.SubjectAssignment
import com.example.data.TeachingSchedule
import com.example.reminder.JournalReminderScheduler
import com.example.ui.GradebookSnapshot
import kotlinx.coroutines.launch

@Composable
fun GeneralSettingsScreen(
    initialSettings: GeneralSettings,
    holidayConfig: HolidayConfig,
    snapshot: GradebookSnapshot,
    accountTeacherName: String,
    accountEmail: String,
    lastCloudSyncMillis: Long,
    availableClasses: List<String>,
    schedules: List<TeachingSchedule>,
    onSave: (GeneralSettings) -> Unit,
    onSaveHolidayConfig: (HolidayConfig, String) -> Unit,
    onForceSync: ((Boolean) -> Unit) -> Unit,
    onRestoreBackup: (ParsedBackupPayload, RestoreMode, (Result<RestoreStats>) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var remindersEnabled by remember {
        mutableStateOf(JournalReminderScheduler.isRemindersEnabled(context))
    }
    var hasNotifPermission by remember {
        mutableStateOf(JournalReminderScheduler.canPostNotifications(context))
    }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || JournalReminderScheduler.canPostNotifications(context)
        if (hasNotifPermission) {
            remindersEnabled = true
            JournalReminderScheduler.setRemindersEnabled(context, true, schedules)
            onShowMessage("Pengingat notifikasi diaktifkan")
        } else {
            remindersEnabled = false
            JournalReminderScheduler.setRemindersEnabled(context, false, schedules)
            onShowMessage("Izin notifikasi ditolak. Aktifkan di Pengaturan perangkat agar pengingat muncul.")
        }
    }

    var schoolName by remember(initialSettings) { mutableStateOf(initialSettings.schoolName) }
    var schoolIdentifier by remember(initialSettings) { mutableStateOf(initialSettings.schoolIdentifier) }
    var schoolAddress by remember(initialSettings) { mutableStateOf(initialSettings.schoolAddress) }
    var logoBase64 by remember(initialSettings) { mutableStateOf(initialSettings.logoBase64) }
    var principalName by remember(initialSettings) { mutableStateOf(initialSettings.principalName) }
    var principalNip by remember(initialSettings) { mutableStateOf(initialSettings.principalNip) }
    var teacherName by remember(initialSettings, accountTeacherName) {
        mutableStateOf(
            if (initialSettings.isSaved || initialSettings.teacherName.isNotBlank()) {
                initialSettings.teacherName
            } else {
                accountTeacherName
            }
        )
    }
    var teacherNip by remember(initialSettings) { mutableStateOf(initialSettings.teacherNip) }
    var academicYear by remember(initialSettings) { mutableStateOf(initialSettings.academicYear) }
    var semester by remember(initialSettings) { mutableStateOf(initialSettings.semester) }
    var subjectAssignments by remember(initialSettings) {
        mutableStateOf(
            initialSettings.effectiveAssignments.ifEmpty {
                listOf(SubjectAssignment(subject = "", classes = emptyList()))
            }
        )
    }
    var manualAddedClasses by remember { mutableStateOf<List<String>>(emptyList()) }
    var manualClassDraft by remember { mutableStateOf("") }

    var isEncodingLogo by remember { mutableStateOf(false) }
    var inlineSavedBanner by remember { mutableStateOf<String?>(null) }
    var savedCollapseToken by remember { mutableIntStateOf(0) }
    var showBackupSyncSheet by remember { mutableStateOf(false) }

    val registeredClasses = remember(availableClasses, subjectAssignments, manualAddedClasses) {
        (availableClasses + subjectAssignments.flatMap { it.classes } + manualAddedClasses)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
    }

    val derivedSubjectsSummary = remember(subjectAssignments) {
        subjectAssignments
            .map { it.subject.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")
    }
    val derivedClassesSummary = remember(subjectAssignments) {
        subjectAssignments
            .flatMap { it.classes }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")
    }

    val logoBitmap = remember(logoBase64) {
        JournalPhotoCodec.decodeBase64ToImageBitmap(logoBase64)
    }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isEncodingLogo = true
                val result = JournalPhotoCodec.encodeLogoUriToBase64(context, uri)
                isEncodingLogo = false
                result.onSuccess { encoded ->
                    logoBase64 = encoded
                    inlineSavedBanner = null
                }.onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Gagal memuat logo madrasah")
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Pengaturan Umum",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Identitas madrasah, kepala madrasah, guru, mata pelajaran, dan checklist kelas. Otomatis tampil di jadwal mengajar & cetak PDF Jurnal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // On/Off Toggle Card for Journal Notification Reminders
        val activeReminderDisplay = remindersEnabled && hasNotifPermission
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (activeReminderDisplay) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            border = BorderStroke(
                1.dp,
                if (activeReminderDisplay) {
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("general_notifications_reminder_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (activeReminderDisplay) {
                        Icons.Filled.NotificationsActive
                    } else {
                        Icons.Filled.NotificationsOff
                    },
                    contentDescription = null,
                    tint = if (activeReminderDisplay) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Pengingat Notifikasi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            remindersEnabled && hasNotifPermission ->
                                "Aktif — notifikasi muncul sesuai jadwal mengajar."
                            remindersEnabled && !hasNotifPermission ->
                                "Izin notifikasi perangkat belum aktif."
                            else ->
                                "Nonaktif — pengingat notifikasi jurnal dimatikan."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = remindersEnabled && hasNotifPermission,
                    onCheckedChange = { wantEnabled ->
                        if (wantEnabled) {
                            val canPost = JournalReminderScheduler.canPostNotifications(context)
                            hasNotifPermission = canPost
                            if (canPost) {
                                remindersEnabled = true
                                JournalReminderScheduler.setRemindersEnabled(context, true, schedules)
                                onShowMessage("Pengingat notifikasi diaktifkan")
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                remindersEnabled = true
                                JournalReminderScheduler.setRemindersEnabled(context, true, schedules)
                                onShowMessage("Aktifkan notifikasi PenGuru di Pengaturan perangkat.")
                            }
                        } else {
                            remindersEnabled = false
                            JournalReminderScheduler.setRemindersEnabled(context, false, schedules)
                            onShowMessage("Pengingat notifikasi dinonaktifkan")
                        }
                    },
                    modifier = Modifier.testTag("general_notifications_reminder_switch")
                )
            }
        }

        // Google Drive Backup/Restore & Sinkronisasi Antar HP
        BackupSyncEntryCard(
            accountEmail = accountEmail,
            lastCloudSyncMillis = lastCloudSyncMillis,
            snapshot = snapshot,
            onOpenSheet = { showBackupSyncSheet = true }
        )

        // Pengaturan Hari Libur (Libur Pekan, Tanggal Merah, Semester, Kegiatan)
        HolidaySettingsCard(
            holidayConfig = holidayConfig,
            onSaveHolidayConfig = onSaveHolidayConfig
        )

        // Live Kop Surat Preview Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("general_settings_header_preview")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isEncodingLogo -> CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.5.dp
                            )

                            logoBitmap != null -> Image(
                                bitmap = logoBitmap,
                                contentDescription = "Logo madrasah",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                            )

                            else -> Icon(
                                imageVector = Icons.Filled.AccountBalance,
                                contentDescription = "Ikon madrasah",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = schoolName.trim().ifBlank { "Nama Madrasah Belum Diisi" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (schoolIdentifier.isNotBlank()) {
                        Text(
                            text = "NPSN/NSM: ${schoolIdentifier.trim()}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = schoolAddress.trim().ifBlank { "Alamat madrasah akan tampil di sini" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaLine = listOfNotNull(
                        academicYear.trim().takeIf { it.isNotBlank() }?.let { "TA $it" },
                        semester.trim().takeIf { it.isNotBlank() }?.let { "Sem. $it" },
                        derivedSubjectsSummary.takeIf { it.isNotBlank() }?.let { "Mapel: $it" },
                        derivedClassesSummary.takeIf { it.isNotBlank() }?.let { "Kelas: $it" }
                    ).joinToString(" • ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Section 1: Logo & Identitas Madrasah
        SettingsSectionCard(
            title = "Identitas Madrasah",
            icon = Icons.Filled.AccountBalance
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        logoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isEncodingLogo,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("general_pick_logo_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (logoBase64.isBlank()) "Pilih Logo Madrasah" else "Ganti Logo")
                }

                if (logoBase64.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            logoBase64 = ""
                            inlineSavedBanner = null
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("general_remove_logo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus logo",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            OutlinedTextField(
                value = schoolName,
                onValueChange = {
                    schoolName = it.take(120)
                    inlineSavedBanner = null
                },
                label = { Text("Nama Madrasah") },
                placeholder = { Text("Contoh: MAN 1 Kota Bandung / MTsN 2") },
                leadingIcon = { Icon(Icons.Filled.AccountBalance, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_school_name_input")
            )

            OutlinedTextField(
                value = schoolIdentifier,
                onValueChange = {
                    schoolIdentifier = it.take(40)
                    inlineSavedBanner = null
                },
                label = { Text("NPSN / NSM") },
                placeholder = { Text("Contoh: 20219234 / 131132730001") },
                leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_school_id_input")
            )

            OutlinedTextField(
                value = schoolAddress,
                onValueChange = {
                    schoolAddress = it.take(250)
                    inlineSavedBanner = null
                },
                label = { Text("Alamat") },
                placeholder = { Text("Jalan, Kecamatan, Kabupaten/Kota, Kode Pos") },
                leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_school_address_input")
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            OutlinedTextField(
                value = academicYear,
                onValueChange = {
                    academicYear = it.take(25)
                    inlineSavedBanner = null
                },
                label = { Text("Tahun Ajaran") },
                placeholder = { Text("Contoh: 2025/2026") },
                leadingIcon = { Icon(Icons.Filled.CalendarMonth, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_academic_year_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Semester",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf("Ganjil", "Genap").forEach { option ->
                        val selected = semester.equals(option, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                semester = if (selected) "" else option
                                inlineSavedBanner = null
                            },
                            label = {
                                Text(
                                    text = "Semester $option",
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("general_semester_${option.lowercase()}")
                        )
                    }
                }
            }
        }

        // Section 2: Kepala Madrasah
        SettingsSectionCard(
            title = "Kepala Madrasah",
            icon = Icons.Filled.Person
        ) {
            OutlinedTextField(
                value = principalName,
                onValueChange = {
                    principalName = it.take(100)
                    inlineSavedBanner = null
                },
                label = { Text("Nama Kepala Madrasah") },
                placeholder = { Text("Contoh: Drs. H. Ahmad Fauzi, M.Pd.") },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_principal_name_input")
            )

            OutlinedTextField(
                value = principalNip,
                onValueChange = {
                    principalNip = it.take(40)
                    inlineSavedBanner = null
                },
                label = { Text("NIP Kepala") },
                placeholder = { Text("Contoh: 196805121995031002") },
                leadingIcon = { Icon(Icons.Filled.Numbers, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_principal_nip_input")
            )
        }

        // Section 3: Guru & Mata Pelajaran (Multi-Subject + Class Checklist)
        SettingsSectionCard(
            title = "Guru & Mata Pelajaran",
            icon = Icons.Filled.School
        ) {
            OutlinedTextField(
                value = teacherName,
                onValueChange = {
                    teacherName = it.take(100)
                    inlineSavedBanner = null
                },
                label = { Text("Nama Guru") },
                placeholder = { Text("Nama lengkap beserta gelar") },
                leadingIcon = { Icon(Icons.Filled.School, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_teacher_name_input")
            )

            OutlinedTextField(
                value = teacherNip,
                onValueChange = {
                    teacherNip = it.take(40)
                    inlineSavedBanner = null
                },
                label = { Text("NIP Guru") },
                placeholder = { Text("Contoh: 199004152019032008") },
                leadingIcon = { Icon(Icons.Filled.Numbers, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_teacher_nip_input")
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mata Pelajaran yang Diampu",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "${subjectAssignments.count { it.subject.isNotBlank() }} mapel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Tambahkan 1 atau lebih mata pelajaran dan centang kelas yang diajar. Saat input jadwal, mapel akan terisi otomatis atau muncul sebagai dropdown jika ada lebih dari 1 mapel di kelas yang sama.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Optional manual class adder when no classes exist yet in Students/Schedules
            if (registeredClasses.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Belum ada kelas terdaftar dari tab Murid. Anda bisa menambahkan murid terlebih dahulu atau daftarkan nama kelas di bawah ini:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = manualClassDraft,
                                onValueChange = { manualClassDraft = it.take(50) },
                                label = { Text("Nama Kelas") },
                                placeholder = { Text("Misal: X IPA 1") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("general_manual_class_input")
                            )
                            FilledTonalButton(
                                onClick = {
                                    val clean = manualClassDraft.trim()
                                    if (clean.isNotEmpty()) {
                                        manualAddedClasses = (manualAddedClasses + clean).distinct()
                                        manualClassDraft = ""
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("general_add_manual_class_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tambah")
                            }
                        }
                    }
                }
            }

            // Multi-subject assignment cards
            subjectAssignments.forEachIndexed { index, assignment ->
                SubjectAssignmentCard(
                    index = index,
                    assignment = assignment,
                    canRemove = subjectAssignments.size > 1,
                    registeredClasses = registeredClasses,
                    initiallyCollapsed = initialSettings.isSaved && assignment.subject.isNotBlank(),
                    collapseSignal = savedCollapseToken,
                    onSubjectChange = { newSubject ->
                        subjectAssignments = subjectAssignments.mapIndexed { i, item ->
                            if (i == index) item.copy(subject = newSubject.take(80)) else item
                        }
                        inlineSavedBanner = null
                    },
                    onToggleClass = { className ->
                        subjectAssignments = subjectAssignments.mapIndexed { i, item ->
                            if (i == index) {
                                val updatedClasses = if (item.classes.any { it.equals(className, ignoreCase = true) }) {
                                    item.classes.filterNot { it.equals(className, ignoreCase = true) }
                                } else {
                                    (item.classes + className).distinct()
                                }
                                item.copy(classes = updatedClasses)
                            } else {
                                item
                            }
                        }
                        inlineSavedBanner = null
                    },
                    onSelectAllClasses = { selectAll ->
                        subjectAssignments = subjectAssignments.mapIndexed { i, item ->
                            if (i == index) {
                                item.copy(classes = if (selectAll) registeredClasses else emptyList())
                            } else {
                                item
                            }
                        }
                        inlineSavedBanner = null
                    },
                    onRemove = {
                        subjectAssignments = subjectAssignments.filterIndexed { i, _ -> i != index }
                        inlineSavedBanner = null
                    }
                )
            }

            if (subjectAssignments.size < GeneralSettings.MAX_SUBJECT_ASSIGNMENTS) {
                FilledTonalButton(
                    onClick = {
                        subjectAssignments = subjectAssignments + SubjectAssignment(
                            subject = "",
                            classes = emptyList()
                        )
                        inlineSavedBanner = null
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("general_add_subject_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Tambah Mata Pelajaran Lain")
                }
            }
        }

        inlineSavedBanner?.let { msg ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_settings_feedback_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        Button(
            onClick = {
                val cleanedAssignments = subjectAssignments
                    .map { item ->
                        SubjectAssignment(
                            subject = item.subject.trim().take(80),
                            classes = item.classes.map { it.trim().take(50) }.filter { it.isNotEmpty() }.distinct()
                        )
                    }
                    .filter { it.subject.isNotEmpty() }
                    .take(GeneralSettings.MAX_SUBJECT_ASSIGNMENTS)

                val summarySubjects = cleanedAssignments
                    .map { it.subject }
                    .distinct()
                    .joinToString(", ")
                    .take(100)
                val summaryClasses = cleanedAssignments
                    .flatMap { it.classes }
                    .distinct()
                    .joinToString(", ")
                    .take(150)

                val payload = GeneralSettings(
                    schoolName = schoolName.trim(),
                    schoolIdentifier = schoolIdentifier.trim(),
                    schoolAddress = schoolAddress.trim(),
                    logoBase64 = logoBase64,
                    principalName = principalName.trim(),
                    principalNip = principalNip.trim(),
                    teacherName = teacherName.trim(),
                    teacherNip = teacherNip.trim(),
                    subjectTaught = summarySubjects,
                    classesTaught = summaryClasses,
                    subjectAssignments = cleanedAssignments,
                    academicYear = academicYear.trim(),
                    semester = semester.trim(),
                    isSaved = true
                )
                onSave(payload)
                savedCollapseToken += 1
                inlineSavedBanner = "Pengaturan umum tersimpan (${cleanedAssignments.size} mata pelajaran) dan daftar centang kelas diringkas."
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("general_settings_save_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Save,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Simpan Pengaturan Umum")
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showBackupSyncSheet) {
        BackupSyncModalSheet(
            accountEmail = accountEmail,
            snapshot = snapshot,
            lastCloudSyncMillis = lastCloudSyncMillis,
            onForceSync = onForceSync,
            onRestoreBackup = onRestoreBackup,
            onShowMessage = onShowMessage,
            onDismiss = { showBackupSyncSheet = false }
        )
    }
}

@Composable
private fun SubjectAssignmentCard(
    index: Int,
    assignment: SubjectAssignment,
    canRemove: Boolean,
    registeredClasses: List<String>,
    initiallyCollapsed: Boolean,
    collapseSignal: Int,
    onSubjectChange: (String) -> Unit,
    onToggleClass: (String) -> Unit,
    onSelectAllClasses: (Boolean) -> Unit,
    onRemove: () -> Unit
) {
    val hasSubject = assignment.subject.isNotBlank()
    val selectedCount = assignment.classes.size
    val allSelected = registeredClasses.isNotEmpty() &&
        registeredClasses.all { cls -> assignment.classes.any { it.equals(cls, ignoreCase = true) } }

    var isChecklistExpanded by remember(index) {
        mutableStateOf(hasSubject && !initiallyCollapsed)
    }
    var hadSubjectBefore by remember(index) { mutableStateOf(hasSubject) }

    // Automatically open class checklist when teacher starts typing a subject name,
    // and hide it again if subject name is cleared.
    LaunchedEffect(hasSubject) {
        if (hasSubject && !hadSubjectBefore) {
            isChecklistExpanded = true
        } else if (!hasSubject) {
            isChecklistExpanded = false
        }
        hadSubjectBefore = hasSubject
    }

    // Collapse class checklist cleanly after saving Pengaturan Umum
    LaunchedEffect(collapseSignal) {
        if (collapseSignal > 0) {
            isChecklistExpanded = false
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("general_subject_card_$index")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Mapel ${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedCount > 0) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        }
                    ) {
                        Text(
                            text = if (selectedCount > 0) "$selectedCount kelas dipilih" else "Semua kelas",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selectedCount > 0) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (canRemove) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("general_remove_subject_$index")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus mata pelajaran ${index + 1}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = assignment.subject,
                onValueChange = onSubjectChange,
                label = { Text("Mata Pelajaran yang Diampu") },
                placeholder = { Text("Contoh: Fisika, Matematika, Fiqih") },
                leadingIcon = { Icon(Icons.Filled.MenuBook, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("general_subject_input_$index")
            )

            if (!hasSubject) {
                Text(
                    text = "Tulis nama mata pelajaran di atas untuk memunculkan pilihan centang kelas.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
            } else {
                // Collapsible summary bar — allows keeping checked classes saved & hidden
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { isChecklistExpanded = !isChecklistExpanded }
                        .testTag("general_toggle_checklist_visibility_$index")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isChecklistExpanded) "Untuk Kelas (Centang)" else "Kelas Terpilih",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (assignment.classes.isEmpty()) {
                                        "Belum ada kelas dicentang"
                                    } else {
                                        assignment.classes.joinToString(", ")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (isChecklistExpanded) "Sembunyikan" else "Pilih",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Icon(
                                imageVector = if (isChecklistExpanded) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = if (isChecklistExpanded) "Sembunyikan daftar kelas" else "Tampilkan daftar kelas",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isChecklistExpanded,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (registeredClasses.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Centang kelas yang diajar:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(
                                    onClick = { onSelectAllClasses(!allSelected) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("general_toggle_all_classes_$index")
                                ) {
                                    Text(if (allSelected) "Batal Semua" else "Pilih Semua")
                                }
                            }
                            registeredClasses.chunked(2).forEach { rowClasses ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowClasses.forEach { className ->
                                        val isChecked = assignment.classes.any { it.equals(className, ignoreCase = true) }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isChecked) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerLow
                                            },
                                            border = BorderStroke(
                                                width = if (isChecked) 1.4.dp else 1.dp,
                                                color = if (isChecked) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable(role = Role.Checkbox) { onToggleClass(className) }
                                                .testTag("general_subject_${index}_class_$className")
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Checkbox(
                                                    checked = isChecked,
                                                    onCheckedChange = null
                                                )
                                                Text(
                                                    text = className,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isChecked) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                    if (rowClasses.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Daftar kelas akan otomatis muncul di sini setelah Anda menambahkan kelas atau data murid.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}
