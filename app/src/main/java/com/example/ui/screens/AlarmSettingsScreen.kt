package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.material3.TimePicker
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AlarmCategory
import com.example.data.HolidayConfig
import com.example.data.ScheduleDay
import com.example.data.TeacherAlarm
import com.example.reminder.JournalReminderScheduler
import com.example.reminder.TeacherAlarmScheduler
import com.example.ui.theme.MonoScoreLarge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmSettingsScreen(
    alarms: List<TeacherAlarm>,
    holidayConfig: HolidayConfig,
    onAddAlarm: (
        title: String,
        category: AlarmCategory,
        hour: Int,
        minute: Int,
        activeDays: List<Int>,
        enabled: Boolean,
        snoozeMinutes: Int,
        soundUri: String,
        soundTitle: String,
        skipHolidays: Boolean,
        vibrate: Boolean,
        notes: String
    ) -> Unit,
    onUpdateAlarm: (
        alarm: TeacherAlarm,
        title: String,
        category: AlarmCategory,
        hour: Int,
        minute: Int,
        activeDays: List<Int>,
        enabled: Boolean,
        snoozeMinutes: Int,
        soundUri: String,
        soundTitle: String,
        skipHolidays: Boolean,
        vibrate: Boolean,
        notes: String
    ) -> Unit,
    onToggleAlarmEnabled: (TeacherAlarm, Boolean) -> Unit,
    onDeleteAlarm: (TeacherAlarm) -> Unit,
    onCreateStarterAlarms: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showFormSheet by remember { mutableStateOf(false) }
    var editingAlarm by remember { mutableStateOf<TeacherAlarm?>(null) }
    var presetForNewAlarm by remember { mutableStateOf<AlarmCategory?>(null) }
    var deletingAlarm by remember { mutableStateOf<TeacherAlarm?>(null) }
    var snoozeRefreshTick by remember { mutableIntStateOf(0) }

    var hasNotifPermission by remember {
        mutableStateOf(JournalReminderScheduler.canPostNotifications(context))
    }
    var hasExactAlarmPermission by remember {
        mutableStateOf(TeacherAlarmScheduler.canScheduleExactAlarms(context))
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted || JournalReminderScheduler.canPostNotifications(context)
        if (hasNotifPermission) {
            onShowMessage("Izin notifikasi alarm aktif")
        } else {
            onShowMessage("Izin notifikasi diperlukan agar layar alarm muncul tepat waktu")
        }
    }

    val exactAlarmLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        hasExactAlarmPermission = TeacherAlarmScheduler.canScheduleExactAlarms(context)
        if (hasExactAlarmPermission) {
            TeacherAlarmScheduler.syncAlarms(context, alarms, holidayConfig)
            onShowMessage("Izin alarm tepat waktu aktif")
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header row (single line + symbol-only Add button)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alarm Pengingat",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${alarms.count { it.enabled }} aktif dari ${alarms.size} alarm • Suara berulang & snooze 10 mnt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalIconButton(
                    onClick = {
                        editingAlarm = null
                        presetForNewAlarm = null
                        showFormSheet = true
                    },
                    modifier = Modifier.testTag("alarm_add_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Tambah alarm baru"
                    )
                }
            }

            // Permissions banner (if needed on Android 12/13+)
            if (!hasNotifPermission || !hasExactAlarmPermission) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_permission_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (!hasNotifPermission) {
                                "Aktifkan izin notifikasi agar layar alarm & snooze muncul tepat waktu."
                            } else {
                                "Izinkan Alarm Tepat Waktu agar bunyi tidak tertunda saat layar mati."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else if (!hasExactAlarmPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    exactAlarmLauncher.launch(intent)
                                }
                            },
                            modifier = Modifier.testTag("alarm_grant_permission_button")
                        ) {
                            Text("Izinkan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Quick-add preset strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    AlarmCategory.BERANGKAT,
                    AlarmCategory.ABSEN_MASUK,
                    AlarmCategory.ABSEN_PULANG
                ).forEach { cat ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            editingAlarm = null
                            presetForNewAlarm = cat
                            showFormSheet = true
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(cat.label) },
                        modifier = Modifier.testTag("alarm_quick_preset_${cat.name.lowercase()}")
                    )
                }
            }
        }

        if (alarms.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.TopCenter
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
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Belum Ada Alarm Pengingat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Buat alarm berbunyi berulang ala alarm HP (snooze otomatis tiap 10 menit & pilih nada dering) untuk berangkat sekolah, absensi masuk Pusaka, dan absensi pulang Pusaka.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onCreateStarterAlarms,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("alarm_create_starter_pack_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pasang 3 Alarm Default (Berangkat & Pusaka)")
                        }
                        OutlinedButton(
                            onClick = {
                                editingAlarm = null
                                presetForNewAlarm = null
                                showFormSheet = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("alarm_empty_add_custom_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buat Alarm Kustom")
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(alarms, key = { it.id }) { alarm ->
                    val snoozeUntil = remember(alarm.id, snoozeRefreshTick) {
                        TeacherAlarmScheduler.activeSnoozeUntilMillis(context, alarm.id)
                    }
                    TeacherAlarmCard(
                        alarm = alarm,
                        holidayConfig = holidayConfig,
                        snoozeUntilMillis = snoozeUntil,
                        onToggleEnabled = { enabled ->
                            if (!enabled) {
                                TeacherAlarmScheduler.cancelSnooze(context, alarm.id)
                                snoozeRefreshTick += 1
                            }
                            onToggleAlarmEnabled(alarm, enabled)
                        },
                        onCancelSnooze = {
                            TeacherAlarmScheduler.cancelSnooze(context, alarm.id)
                            snoozeRefreshTick += 1
                            onShowMessage("Tunda (snooze) alarm \"${alarm.title}\" dibatalkan")
                        },
                        onTestRing = {
                            TeacherAlarmScheduler.triggerTestAlarm(context, alarm)
                        },
                        onEdit = {
                            editingAlarm = alarm
                            presetForNewAlarm = null
                            showFormSheet = true
                        },
                        onDelete = { deletingAlarm = alarm }
                    )
                }
            }
        }
    }

    if (showFormSheet) {
        AlarmFormSheet(
            editingAlarm = editingAlarm,
            initialPreset = presetForNewAlarm,
            onDismiss = {
                showFormSheet = false
                editingAlarm = null
                presetForNewAlarm = null
            },
            onSave = { title, cat, hour, minute, activeDays, enabled, snoozeMinutes, soundUri, soundTitle, skipHolidays, vibrate, notes ->
                val target = editingAlarm
                if (target == null) {
                    onAddAlarm(
                        title,
                        cat,
                        hour,
                        minute,
                        activeDays,
                        enabled,
                        snoozeMinutes,
                        soundUri,
                        soundTitle,
                        skipHolidays,
                        vibrate,
                        notes
                    )
                } else {
                    onUpdateAlarm(
                        target,
                        title,
                        cat,
                        hour,
                        minute,
                        activeDays,
                        enabled,
                        snoozeMinutes,
                        soundUri,
                        soundTitle,
                        skipHolidays,
                        vibrate,
                        notes
                    )
                }
                showFormSheet = false
                editingAlarm = null
                presetForNewAlarm = null
            }
        )
    }

    deletingAlarm?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingAlarm = null },
            title = { Text("Hapus Alarm?") },
            text = { Text("Alarm \"${target.title}\" (${target.formattedTime}) akan dihapus permanen.") },
            confirmButton = {
                Button(
                    onClick = {
                        TeacherAlarmScheduler.cancelSnooze(context, target.id)
                        onDeleteAlarm(target)
                        deletingAlarm = null
                    },
                    modifier = Modifier.testTag("alarm_confirm_delete_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingAlarm = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun TeacherAlarmCard(
    alarm: TeacherAlarm,
    holidayConfig: HolidayConfig,
    snoozeUntilMillis: Long?,
    onToggleEnabled: (Boolean) -> Unit,
    onCancelSnooze: () -> Unit,
    onTestRing: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val nextTriggerLabel = remember(alarm, holidayConfig) {
        if (!alarm.enabled) return@remember "Nonaktif"
        val nextMillis = TeacherAlarmScheduler.computeNextTriggerMillis(alarm, holidayConfig)
            ?: return@remember "Tidak ada jadwal aktif"
        SimpleDateFormat("EEE, d MMM • HH:mm", Locale("id", "ID")).format(Date(nextMillis))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (alarm.enabled) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = if (alarm.enabled) 1.2.dp else 1.dp,
            color = if (alarm.enabled) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alarm_card_${alarm.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = alarm.formattedTime,
                            style = MonoScoreLarge.copy(fontSize = 28.sp),
                            fontWeight = FontWeight.Bold,
                            color = if (alarm.enabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (alarm.enabled) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            }
                        ) {
                            Text(
                                text = alarm.formattedDaysSummary,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (alarm.enabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(
                        text = alarm.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (alarm.notes.isNotBlank()) {
                        Text(
                            text = alarm.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Switch(
                    checked = alarm.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("alarm_toggle_${alarm.id}")
                )
            }

            // Metadata chips row (sound + snooze interval + holiday skip + next ring)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlarmInfoBadge(
                    icon = Icons.Filled.MusicNote,
                    text = alarm.displaySoundTitle
                )
                AlarmInfoBadge(
                    icon = Icons.Filled.Snooze,
                    text = "Ulang ${alarm.safeSnoozeMinutes} mnt"
                )
                if (alarm.skipHolidays) {
                    AlarmInfoBadge(
                        icon = Icons.Filled.AccessTime,
                        text = "Lewati libur"
                    )
                }
            }

            // Active Snooze banner if currently snoozed
            if (snoozeUntilMillis != null) {
                val snoozeTimeStr = remember(snoozeUntilMillis) {
                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(snoozeUntilMillis))
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Sedang ditunda • Berbunyi lagi pukul $snoozeTimeStr",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        TextButton(onClick = onCancelSnooze) {
                            Text("Batalkan", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Berikutnya: $nextTriggerLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onTestRing,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.testTag("alarm_test_${alarm.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("Tes", style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("alarm_edit_${alarm.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Ubah alarm ${alarm.title}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("alarm_delete_${alarm.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Hapus alarm ${alarm.title}",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlarmInfoBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlarmFormSheet(
    editingAlarm: TeacherAlarm?,
    initialPreset: AlarmCategory?,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        category: AlarmCategory,
        hour: Int,
        minute: Int,
        activeDays: List<Int>,
        enabled: Boolean,
        snoozeMinutes: Int,
        soundUri: String,
        soundTitle: String,
        skipHolidays: Boolean,
        vibrate: Boolean,
        notes: String
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val startCategory = editingAlarm?.categoryEnum ?: initialPreset ?: AlarmCategory.BERANGKAT
    var category by remember(editingAlarm, initialPreset) { mutableStateOf(startCategory) }
    var title by remember(editingAlarm, initialPreset) {
        mutableStateOf(editingAlarm?.title ?: initialPreset?.defaultTitle ?: "")
    }
    var hour by remember(editingAlarm, initialPreset) {
        mutableIntStateOf(editingAlarm?.hour ?: initialPreset?.defaultHour ?: 6)
    }
    var minute by remember(editingAlarm, initialPreset) {
        mutableIntStateOf(editingAlarm?.minute ?: initialPreset?.defaultMinute ?: 30)
    }
    var activeDays by remember(editingAlarm) {
        mutableStateOf(editingAlarm?.sortedActiveDays ?: listOf(1, 2, 3, 4, 5, 6))
    }
    var snoozeMinutes by remember(editingAlarm) {
        mutableIntStateOf(editingAlarm?.safeSnoozeMinutes ?: 10)
    }
    var soundUri by remember(editingAlarm) {
        mutableStateOf(editingAlarm?.soundUri ?: "")
    }
    var soundTitle by remember(editingAlarm) {
        mutableStateOf(editingAlarm?.displaySoundTitle ?: "Default Alarm HP")
    }
    var skipHolidays by remember(editingAlarm) {
        mutableStateOf(editingAlarm?.skipHolidays ?: true)
    }
    var vibrate by remember(editingAlarm) {
        mutableStateOf(editingAlarm?.vibrate ?: true)
    }
    var notes by remember(editingAlarm, initialPreset) {
        mutableStateOf(editingAlarm?.notes ?: initialPreset?.defaultNotes ?: "")
    }
    var showTimePicker by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Sound preview state inside the form
    var previewRingtone by remember { mutableStateOf<Ringtone?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    fun stopPreview() {
        try {
            previewRingtone?.stop()
        } catch (_: Exception) {
        }
        previewRingtone = null
        isPreviewPlaying = false
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            stopPreview()
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            if (pickedUri != null) {
                soundUri = pickedUri.toString()
                val titleFromSystem = try {
                    RingtoneManager.getRingtone(context, pickedUri)?.getTitle(context)
                } catch (_: Exception) {
                    null
                }
                soundTitle = titleFromSystem?.takeIf { it.isNotBlank() }?.take(100) ?: "Nada Alarm Pilihan"
            } else {
                soundUri = ""
                soundTitle = "Default Alarm HP"
            }
        }
    }

    val formattedTime = remember(hour, minute) {
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    }

    ModalBottomSheet(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        },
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
                text = if (editingAlarm == null) "Tambah Alarm Pengingat" else "Ubah Alarm Pengingat",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            // Category / Preset selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AlarmCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = {
                            category = cat
                            if (editingAlarm == null) {
                                title = cat.defaultTitle
                                hour = cat.defaultHour
                                minute = cat.defaultMinute
                                notes = cat.defaultNotes
                            }
                            errorMessage = null
                        },
                        label = { Text(cat.label) },
                        modifier = Modifier.testTag("alarm_form_cat_${cat.name.lowercase()}")
                    )
                }
            }

            // Prominent Time Selector Button
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(role = Role.Button) { showTimePicker = true }
                    .testTag("alarm_form_time_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Waktu Alarm",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formattedTime,
                            style = MonoScoreLarge.copy(fontSize = 36.sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = { showTimePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccessTime,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ubah Jam")
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(80)
                    errorMessage = null
                },
                label = { Text("Judul Alarm *") },
                placeholder = { Text("Mis. Absensi Masuk Pusaka / Berangkat Sekolah") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alarm_form_title_input")
            )

            // Active Days of Week
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Hari Aktif",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = { activeDays = listOf(1, 2, 3, 4, 5) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) { Text("Sen–Jum", style = MaterialTheme.typography.labelSmall) }
                        TextButton(
                            onClick = { activeDays = listOf(1, 2, 3, 4, 5, 6) },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) { Text("Sen–Sab", style = MaterialTheme.typography.labelSmall) }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ScheduleDay.entries.forEach { day ->
                        val selected = day.isoDay in activeDays
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Checkbox) {
                                    activeDays = if (selected) {
                                        activeDays - day.isoDay
                                    } else {
                                        (activeDays + day.isoDay).distinct().sorted()
                                    }
                                }
                                .testTag("alarm_form_day_${day.isoDay}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = day.shortLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Ringtone / Alarm Sound Picker + Live Sound Preview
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Suara Alarm",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = soundTitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            if (isPreviewPlaying) {
                                stopPreview()
                            } else {
                                val targetUri = soundUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                                if (targetUri != null) {
                                    try {
                                        val r = RingtoneManager.getRingtone(context, targetUri)
                                        r?.audioAttributes = AudioAttributes.Builder()
                                            .setUsage(AudioAttributes.USAGE_ALARM)
                                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                            .build()
                                        r?.play()
                                        previewRingtone = r
                                        isPreviewPlaying = true
                                    } catch (_: Exception) {
                                        isPreviewPlaying = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.testTag("alarm_form_preview_sound_button")
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = if (isPreviewPlaying) "Hentikan pratinjau suara" else "Putar pratinjau suara",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            stopPreview()
                            val existingUri = soundUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Pilih Suara Alarm")
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                            }
                            ringtonePickerLauncher.launch(intent)
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("alarm_form_pick_sound_button")
                    ) {
                        Text("Pilih")
                    }
                }
            }

            // Snooze / Repeat Interval selector (default 10 menit)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Snooze & Pengulangan Otomatis (sebelum dimatikan)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 10, 15, 20).forEach { mins ->
                        FilterChip(
                            selected = snoozeMinutes == mins,
                            onClick = { snoozeMinutes = mins },
                            label = { Text("$mins mnt") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("alarm_form_snooze_$mins")
                        )
                    }
                }
            }

            // Toggles: Skip Holidays & Vibrate
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Otomatis Lewati Hari Libur",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tidak berbunyi saat libur pekan / tanggal merah yang diatur",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = skipHolidays,
                    onCheckedChange = { skipHolidays = it },
                    modifier = Modifier.testTag("alarm_form_skip_holidays_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Getar Berulang",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "HP ikut bergetar selama alarm berbunyi",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = vibrate,
                    onCheckedChange = { vibrate = it },
                    modifier = Modifier.testTag("alarm_form_vibrate_switch")
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(150) },
                label = { Text("Catatan (Opsional)") },
                placeholder = { Text("Mis. Buka aplikasi Pusaka sebelum jam 07.00") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alarm_form_notes_input")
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
                    onClick = {
                        stopPreview()
                        onDismiss()
                    },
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
                            errorMessage = "Judul alarm wajib diisi."
                            return@Button
                        }
                        stopPreview()
                        onSave(
                            cleanTitle,
                            category,
                            hour,
                            minute,
                            activeDays,
                            editingAlarm?.enabled ?: true,
                            snoozeMinutes,
                            soundUri,
                            soundTitle,
                            skipHolidays,
                            vibrate,
                            notes.trim()
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("alarm_form_save_button")
                ) {
                    Text(if (editingAlarm == null) "Simpan Alarm" else "Perbarui Alarm")
                }
            }
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = hour,
            initialMinute = minute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Pilih Jam Alarm") },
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
                        hour = timePickerState.hour
                        minute = timePickerState.minute
                        showTimePicker = false
                    }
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
