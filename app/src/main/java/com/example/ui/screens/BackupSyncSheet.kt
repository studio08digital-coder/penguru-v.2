package com.example.ui.screens

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BackupCodec
import com.example.data.DriveAuthExpiredException
import com.example.data.DriveBackupFile
import com.example.data.GoogleDriveBackupClient
import com.example.data.ParsedBackupPayload
import com.example.data.RestoreMode
import com.example.data.RestoreStats
import com.example.ui.GradebookSnapshot
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface PendingDriveAction {
    data object UploadBackup : PendingDriveAction
    data object ListBackups : PendingDriveAction
    data class DownloadBackup(val file: DriveBackupFile) : PendingDriveAction
    data class DeleteBackup(val file: DriveBackupFile) : PendingDriveAction
}

private tailrec fun Context?.findActivityForDrive(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityForDrive()
    else -> null
}

@Composable
fun BackupSyncEntryCard(
    accountEmail: String,
    lastCloudSyncMillis: Long,
    snapshot: GradebookSnapshot,
    onOpenSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val syncTimeLabel = remember(lastCloudSyncMillis) {
        SimpleDateFormat("dd MMM, HH:mm", Locale("id", "ID")).format(Date(lastCloudSyncMillis))
    }
    val totalItems = remember(snapshot) {
        snapshot.students.size + snapshot.assessments.size + snapshot.grades.size +
            snapshot.attendance.size + snapshot.journals.size + snapshot.schedules.size + snapshot.alarms.size
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onOpenSheet)
            .testTag("general_backup_sync_entry_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudSync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Google Drive & Sinkronisasi Antar HP",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${accountEmail.ifBlank { "Akun Google aktif" }} • $totalItems data • Sinkron $syncTimeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    text = "Kelola",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupSyncModalSheet(
    accountEmail: String,
    snapshot: GradebookSnapshot,
    lastCloudSyncMillis: Long,
    onForceSync: ((Boolean) -> Unit) -> Unit,
    onRestoreBackup: (ParsedBackupPayload, RestoreMode, (Result<RestoreStats>) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isWorking by remember { mutableStateOf(false) }
    var workingStatus by remember { mutableStateOf("") }
    var inlineBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) } // (isError, text)
    var driveFiles by remember { mutableStateOf<List<DriveBackupFile>>(emptyList()) }
    var hasLoadedDriveList by remember { mutableStateOf(false) }

    var pendingDriveAction by remember { mutableStateOf<PendingDriveAction?>(null) }
    var pendingRestoreSourceLabel by remember { mutableStateOf("") }
    var pendingRestorePayload by remember { mutableStateOf<ParsedBackupPayload?>(null) }
    var pendingDeleteDriveFile by remember { mutableStateOf<DriveBackupFile?>(null) }

    fun executeDriveActionWithToken(
        accessToken: String,
        action: PendingDriveAction,
        allowRetryOnAuthExpired: Boolean = true
    ) {
        scope.launch {
            isWorking = true
            inlineBanner = null
            val result: Result<Unit> = when (action) {
                PendingDriveAction.UploadBackup -> {
                    workingStatus = "Menyiapkan & mengunggah cadangan ke Google Drive..."
                    val fileName = BackupCodec.suggestBackupFileName()
                    val json = withContext(Dispatchers.Default) {
                        BackupCodec.exportSnapshotToJson(snapshot, accountEmail)
                    }
                    GoogleDriveBackupClient.uploadBackupJson(accessToken, fileName, json).map { uploaded ->
                        driveFiles = (listOf(uploaded) + driveFiles.filterNot { it.id == uploaded.id })
                        hasLoadedDriveList = true
                        val msg = "Cadangan \"${uploaded.name}\" berhasil disimpan ke Google Drive (folder ${GoogleDriveBackupClient.BACKUP_FOLDER_NAME})."
                        inlineBanner = false to msg
                        onShowMessage("Backup berhasil diunggah ke Google Drive")
                    }
                }

                PendingDriveAction.ListBackups -> {
                    workingStatus = "Memuat daftar cadangan dari Google Drive..."
                    GoogleDriveBackupClient.listBackupFiles(accessToken).map { files ->
                        driveFiles = files
                        hasLoadedDriveList = true
                        if (files.isEmpty()) {
                            inlineBanner = false to "Belum ada file cadangan PenGuru di Google Drive akun ini. Tekan \"Export ke Drive\" untuk membuat cadangan pertama."
                        }
                    }
                }

                is PendingDriveAction.DownloadBackup -> {
                    workingStatus = "Mengunduh \"${action.file.name}\" dari Google Drive..."
                    GoogleDriveBackupClient.downloadBackupJson(accessToken, action.file.id).mapCatching { rawJson ->
                        val parsed = withContext(Dispatchers.Default) {
                            BackupCodec.parseBackupJson(rawJson)
                        }.getOrThrow()
                        pendingRestoreSourceLabel = "Google Drive • ${action.file.name}"
                        pendingRestorePayload = parsed
                    }
                }

                is PendingDriveAction.DeleteBackup -> {
                    workingStatus = "Menghapus \"${action.file.name}\" dari Google Drive..."
                    GoogleDriveBackupClient.deleteBackupFile(accessToken, action.file.id).map {
                        driveFiles = driveFiles.filterNot { it.id == action.file.id }
                        inlineBanner = false to "Cadangan \"${action.file.name}\" dihapus dari Google Drive."
                    }
                }
            }

            isWorking = false
            workingStatus = ""

            result.onFailure { err ->
                if (err is DriveAuthExpiredException && allowRetryOnAuthExpired) {
                    try {
                        withContext(Dispatchers.IO) {
                            GoogleAuthUtil.clearToken(context, accessToken)
                        }
                    } catch (_: Exception) {
                        // Ignore cache clear failure and let user re-authorize
                    }
                    inlineBanner = true to "Sesi izin Google Drive diperbarui. Silakan tekan tombol lagi untuk melanjutkan."
                } else {
                    inlineBanner = true to (err.localizedMessage ?: "Gagal terhubung ke Google Drive.")
                }
            }
        }
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        val action = pendingDriveAction
        pendingDriveAction = null
        if (action == null) return@rememberLauncherForActivityResult
        if (activityResult.resultCode != Activity.RESULT_OK || activityResult.data == null) {
            isWorking = false
            workingStatus = ""
            inlineBanner = true to "Otorisasi Google Drive dibatalkan."
            return@rememberLauncherForActivityResult
        }
        try {
            val authResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(activityResult.data)
            val token = authResult.accessToken
            if (token.isNullOrBlank()) {
                isWorking = false
                workingStatus = ""
                inlineBanner = true to "Token akses Google Drive tidak diterima. Silakan coba lagi."
            } else {
                executeDriveActionWithToken(token, action, allowRetryOnAuthExpired = false)
            }
        } catch (e: Exception) {
            isWorking = false
            workingStatus = ""
            inlineBanner = true to (e.localizedMessage ?: "Gagal memproses otorisasi Google Drive.")
        }
    }

    fun requestDriveAuthorizationAndRun(action: PendingDriveAction) {
        val activity = context.findActivityForDrive()
        if (activity == null) {
            inlineBanner = true to "Tidak dapat membuka otorisasi Google Drive dari layar ini."
            return
        }
        scope.launch {
            isWorking = true
            workingStatus = "Menghubungkan ke Google Drive (${accountEmail.ifBlank { "akun login" }})..."
            inlineBanner = null
            try {
                val requestBuilder = AuthorizationRequest.builder()
                    .setRequestedScopes(listOf(Scope(GoogleDriveBackupClient.DRIVE_FILE_SCOPE)))
                if (accountEmail.isNotBlank()) {
                    requestBuilder.setAccount(Account(accountEmail, "com.google"))
                }
                val authResult = Identity.getAuthorizationClient(activity)
                    .authorize(requestBuilder.build())
                    .await()

                if (authResult.hasResolution()) {
                    val pendingIntent = authResult.pendingIntent
                    if (pendingIntent != null) {
                        pendingDriveAction = action
                        isWorking = false
                        workingStatus = ""
                        driveAuthLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        )
                    } else {
                        isWorking = false
                        workingStatus = ""
                        inlineBanner = true to "Izin Google Drive diperlukan namun dialog tidak tersedia."
                    }
                } else {
                    val token = authResult.accessToken
                    if (token.isNullOrBlank()) {
                        isWorking = false
                        workingStatus = ""
                        inlineBanner = true to "Gagal mendapatkan akses Google Drive. Coba lagi."
                    } else {
                        executeDriveActionWithToken(token, action)
                    }
                }
            } catch (e: Exception) {
                isWorking = false
                workingStatus = ""
                inlineBanner = true to (
                    e.localizedMessage
                        ?: "Gagal menghubungi layanan Google Drive. Pastikan Google Play Services aktif."
                    )
            }
        }
    }

    // Zero-permission SAF export to HP / Files / Drive app
    val localExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isWorking = true
            workingStatus = "Menyimpan file cadangan ke perangkat..."
            inlineBanner = null
            val saveResult = withContext(Dispatchers.IO) {
                runCatching {
                    val json = BackupCodec.exportSnapshotToJson(snapshot, accountEmail)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Tidak dapat menulis ke lokasi file terpilih.")
                }
            }
            isWorking = false
            workingStatus = ""
            saveResult.onSuccess {
                inlineBanner = false to "File cadangan JSON berhasil disimpan ke HP. Anda dapat menyalinnya ke HP lain atau Google Drive."
                onShowMessage("File cadangan berhasil diekspor")
            }.onFailure { err ->
                inlineBanner = true to (err.localizedMessage ?: "Gagal menyimpan file cadangan.")
            }
        }
    }

    // Zero-permission SAF import from HP / Files / Drive app
    val localImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            isWorking = true
            workingStatus = "Membaca file cadangan..."
            inlineBanner = null
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    val rawBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                        val buffer = input.readBytes()
                        require(buffer.size <= BackupCodec.MAX_BACKUP_BYTES) {
                            "Ukuran file melebihi batas 20 MB."
                        }
                        buffer
                    } ?: error("Tidak dapat membuka file yang dipilih.")
                    BackupCodec.parseBackupJson(rawBytes.toString(Charsets.UTF_8)).getOrThrow()
                }
            }
            isWorking = false
            workingStatus = ""
            readResult.onSuccess { parsed ->
                pendingRestoreSourceLabel = "File Perangkat (.json)"
                pendingRestorePayload = parsed
            }.onFailure { err ->
                inlineBanner = true to (err.localizedMessage ?: "File cadangan tidak valid.")
            }
        }
    }

    val syncTimeFormatted = remember(lastCloudSyncMillis) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(lastCloudSyncMillis))
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isWorking) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Sheet Header
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Google Drive & Sinkronisasi",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Cadangkan data ke Google Drive, pindahkan antar HP, atau sinkronkan otomatis dengan akun Google Anda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isWorking) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.4.dp
                        )
                        Text(
                            text = workingStatus.ifBlank { "Memproses data..." },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            inlineBanner?.let { (isError, msg) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isError) MaterialTheme.colorScheme.errorContainer
                    else MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                        else MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Section 1: Real-time Cross-Device Cloud Sync (Firestore)
            BackupSectionSurface(
                title = "Sinkronisasi Otomatis Antar HP",
                icon = Icons.Filled.CloudDone
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = accountEmail.ifBlank { "Akun Google terhubung" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Terakhir sinkron: $syncTimeFormatted",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Aktif",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Cukup login menggunakan akun Google yang sama di HP lain — seluruh siswa, nilai, absensi, jurnal, jadwal, hari libur, dan alarm akan otomatis tampil di kedua HP.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Compact live stats grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniCountPill("Siswa", snapshot.students.size, Modifier.weight(1f))
                    MiniCountPill("Nilai", snapshot.grades.size, Modifier.weight(1f))
                    MiniCountPill("Absensi", snapshot.attendance.size, Modifier.weight(1f))
                    MiniCountPill("Jurnal", snapshot.journals.size, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MiniCountPill("Penilaian", snapshot.assessments.size, Modifier.weight(1f))
                    MiniCountPill("Jadwal", snapshot.schedules.size, Modifier.weight(1f))
                    MiniCountPill("Alarm", snapshot.alarms.size, Modifier.weight(1f))
                }

                FilledTonalButton(
                    onClick = {
                        isWorking = true
                        workingStatus = "Menyinkronkan data terbaru dari cloud..."
                        inlineBanner = null
                        onForceSync { ok ->
                            isWorking = false
                            workingStatus = ""
                            inlineBanner = if (ok) {
                                false to "Sinkronisasi cloud berhasil. Data HP ini sudah sama dengan server akun Google Anda."
                            } else {
                                true to "Sinkronisasi cloud gagal. Periksa koneksi internet Anda."
                            }
                        }
                    },
                    enabled = !isWorking,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("backup_force_cloud_sync_button")
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sinkronkan Sekarang")
                }
            }

            // Section 2: Google Drive Backup & Restore
            BackupSectionSurface(
                title = "Backup & Restore Google Drive",
                icon = Icons.Filled.FolderShared
            ) {
                Text(
                    text = "Simpan arsip cadangan penuh ke folder \"${GoogleDriveBackupClient.BACKUP_FOLDER_NAME}\" di Google Drive milik ${accountEmail.ifBlank { "akun login Anda" }}, atau pulihkan arsip sebelumnya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { requestDriveAuthorizationAndRun(PendingDriveAction.UploadBackup) },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("backup_export_google_drive_button")
                    ) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export ke Drive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { requestDriveAuthorizationAndRun(PendingDriveAction.ListBackups) },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("backup_import_google_drive_button")
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Impor dari Drive", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (hasLoadedDriveList) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Daftar Cadangan di Google Drive (${driveFiles.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        IconButton(
                            onClick = { requestDriveAuthorizationAndRun(PendingDriveAction.ListBackups) },
                            enabled = !isWorking,
                            modifier = Modifier.testTag("backup_refresh_drive_list_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Muat ulang daftar Google Drive",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (driveFiles.isEmpty()) {
                        Text(
                            text = "Belum ada file cadangan tersimpan di Google Drive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            driveFiles.forEach { file ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Description,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            val meta = listOfNotNull(
                                                file.formattedModifiedTime.takeIf { it.isNotBlank() },
                                                file.formattedSize.takeIf { it.isNotBlank() }
                                            ).joinToString(" • ")
                                            if (meta.isNotBlank()) {
                                                Text(
                                                    text = meta,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                requestDriveAuthorizationAndRun(
                                                    PendingDriveAction.DownloadBackup(file)
                                                )
                                            },
                                            enabled = !isWorking,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("drive_restore_file_${file.id}")
                                        ) {
                                            Text("Impor")
                                        }
                                        IconButton(
                                            onClick = { pendingDeleteDriveFile = file },
                                            enabled = !isWorking,
                                            modifier = Modifier.testTag("drive_delete_file_${file.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Hapus cadangan ${file.name}",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Local HP / SAF Export & Import (.json)
            BackupSectionSurface(
                title = "Export & Import File HP (.json)",
                icon = Icons.Filled.Description
            ) {
                Text(
                    text = "Simpan file cadangan langsung ke memori HP atau bagikan ke HP lain (via WhatsApp/kabel/Drive) tanpa izin penyimpanan tambahan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { localExportLauncher.launch(BackupCodec.suggestBackupFileName()) },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("backup_export_local_json_button")
                    ) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan ke HP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { localImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        enabled = !isWorking,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("backup_import_local_json_button")
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Impor dari HP", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                enabled = !isWorking,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("backup_close_sheet_button")
            ) {
                Text("Tutup")
            }
        }
    }

    // Confirm Restore Dialog
    pendingRestorePayload?.let { payload ->
        RestoreConfirmationDialog(
            sourceLabel = pendingRestoreSourceLabel,
            payload = payload,
            isRestoring = isWorking,
            onDismiss = { if (!isWorking) pendingRestorePayload = null },
            onConfirmRestore = { chosenMode ->
                isWorking = true
                workingStatus = "Memulihkan data & menyinkronkan ke akun Google..."
                inlineBanner = null
                onRestoreBackup(payload, chosenMode) { restoreResult ->
                    isWorking = false
                    workingStatus = ""
                    pendingRestorePayload = null
                    restoreResult.onSuccess { stats ->
                        val modeLabel = if (chosenMode == RestoreMode.REPLACE_ALL) "ditimpa & dipulihkan" else "digabungkan"
                        inlineBanner = false to "Berhasil! ${stats.totalRecords} data & ${stats.settingsRestored} pengaturan telah $modeLabel dan otomatis tersinkron ke cloud."
                    }.onFailure { err ->
                        inlineBanner = true to (err.localizedMessage ?: "Gagal memulihkan cadangan.")
                    }
                }
            }
        )
    }

    // Confirm Delete Drive File Dialog
    pendingDeleteDriveFile?.let { targetFile ->
        AlertDialog(
            onDismissRequest = { pendingDeleteDriveFile = null },
            title = { Text("Hapus Cadangan Drive?") },
            text = {
                Text("File \"${targetFile.name}\" akan dihapus dari Google Drive Anda. Data yang ada di aplikasi PenGuru saat ini tidak terhapus.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteDriveFile = null
                        requestDriveAuthorizationAndRun(PendingDriveAction.DeleteBackup(targetFile))
                    },
                    modifier = Modifier.testTag("confirm_delete_drive_backup_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteDriveFile = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun RestoreConfirmationDialog(
    sourceLabel: String,
    payload: ParsedBackupPayload,
    isRestoring: Boolean,
    onDismiss: () -> Unit,
    onConfirmRestore: (RestoreMode) -> Unit
) {
    val summary = payload.summary
    var selectedMode by remember { mutableStateOf(RestoreMode.MERGE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Konfirmasi Impor Data",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Dibuat: ${summary.formattedExportTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (summary.exportedByEmail.isNotBlank()) {
                            Text(
                                text = "Akun asal: ${summary.exportedByEmail}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Isi cadangan: ${summary.studentCount} siswa • ${summary.assessmentCount} penilaian • ${summary.gradeCount} nilai • ${summary.attendanceCount} absensi • ${summary.journalCount} jurnal • ${summary.scheduleCount} jadwal • ${summary.alarmCount} alarm",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Text(
                    text = "Pilih cara impor:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                RestoreMode.entries.forEach { mode ->
                    val selected = selectedMode == mode
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.RadioButton) { selectedMode = mode }
                            .testTag("restore_mode_${mode.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = null
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = mode.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmRestore(selectedMode) },
                enabled = !isRestoring,
                modifier = Modifier.testTag("confirm_restore_backup_button")
            ) {
                if (isRestoring) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text("Mulai Impor")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isRestoring) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun BackupSectionSurface(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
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
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            content()
        }
    }
}

@Composable
private fun MiniCountPill(
    label: String,
    count: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
