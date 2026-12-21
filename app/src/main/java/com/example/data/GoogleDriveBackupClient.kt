package com.example.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class DriveBackupFile(
    val id: String,
    val name: String,
    val modifiedTimeIso: String,
    val sizeBytes: Long
) {
    val formattedSize: String
        get() = when {
            sizeBytes <= 0L -> ""
            sizeBytes < 1024L -> "$sizeBytes B"
            sizeBytes < 1024L * 1024L -> "${sizeBytes / 1024L} KB"
            else -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024.0 * 1024.0))
        }

    val formattedModifiedTime: String
        get() {
            if (modifiedTimeIso.isBlank()) return ""
            return try {
                val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val date = parser.parse(modifiedTimeIso.take(19)) ?: return modifiedTimeIso
                SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(date)
            } catch (_: Exception) {
                modifiedTimeIso.take(16).replace("T", " ")
            }
        }
}

class DriveAuthExpiredException(message: String = "Sesi izin Google Drive berakhir.") : IOException(message)

object GoogleDriveBackupClient {
    const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    const val BACKUP_FOLDER_NAME = "Backup PenGuru"

    private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
    private const val FOLDER_MIME = "application/vnd.google-apps.folder"
    private const val JSON_MIME = "application/json"
    private val SAFE_DRIVE_FILE_ID = Regex("^[a-zA-Z0-9_\\-]{4,128}$")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun uploadBackupJson(
        accessToken: String,
        fileName: String,
        jsonContent: String
    ): Result<DriveBackupFile> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank()) { "Token akses Google Drive tidak tersedia." }
            val safeFileName = fileName.trim()
                .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                .ifBlank { BackupCodec.suggestBackupFileName() }
                .let { if (it.endsWith(".json", ignoreCase = true)) it else "$it.json" }

            val folderId = ensureBackupFolder(accessToken)

            val metadataJson = JSONObject().apply {
                put("name", safeFileName)
                put("mimeType", JSON_MIME)
                if (!folderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(folderId))
                }
            }.toString()

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(
                    metadataJson.toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .addPart(
                    jsonContent.toRequestBody("application/json; charset=UTF-8".toMediaType())
                )
                .build()

            val url = DRIVE_UPLOAD_URL.toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,name,modifiedTime,size")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                handleHttpErrors(response.code, bodyText)
                val obj = JSONObject(bodyText)
                Result.success(
                    DriveBackupFile(
                        id = obj.optString("id", ""),
                        name = obj.optString("name", safeFileName),
                        modifiedTimeIso = obj.optString("modifiedTime", ""),
                        sizeBytes = obj.optString("size", "0").toLongOrNull()
                            ?: jsonContent.toByteArray(Charsets.UTF_8).size.toLong()
                    )
                )
            }
        } catch (e: DriveAuthExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Gagal mengunggah cadangan ke Google Drive.", e))
        }
    }

    suspend fun listBackupFiles(accessToken: String): Result<List<DriveBackupFile>> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank()) { "Token akses Google Drive tidak tersedia." }
            val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
                .addQueryParameter(
                    "q",
                    "trashed = false and mimeType = 'application/json' and name contains 'PenGuru'"
                )
                .addQueryParameter("orderBy", "modifiedTime desc")
                .addQueryParameter("pageSize", "30")
                .addQueryParameter("fields", "files(id,name,modifiedTime,size)")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                handleHttpErrors(response.code, bodyText)
                val root = JSONObject(bodyText)
                val filesArr = root.optJSONArray("files") ?: JSONArray()
                val files = mutableListOf<DriveBackupFile>()
                for (i in 0 until filesArr.length()) {
                    val obj = filesArr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    if (id.isNotEmpty() && SAFE_DRIVE_FILE_ID.matches(id) && name.isNotEmpty()) {
                        files.add(
                            DriveBackupFile(
                                id = id,
                                name = name,
                                modifiedTimeIso = obj.optString("modifiedTime", ""),
                                sizeBytes = obj.optString("size", "0").toLongOrNull() ?: 0L
                            )
                        )
                    }
                }
                Result.success(files)
            }
        } catch (e: DriveAuthExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Gagal membaca daftar cadangan dari Google Drive.", e))
        }
    }

    suspend fun downloadBackupJson(accessToken: String, fileId: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank()) { "Token akses Google Drive tidak tersedia." }
            val safeId = fileId.trim()
            require(SAFE_DRIVE_FILE_ID.matches(safeId)) { "ID file Google Drive tidak valid." }

            val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
                .addPathSegment(safeId)
                .addQueryParameter("alt", "media")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body
                if (!response.isSuccessful) {
                    handleHttpErrors(response.code, body?.string().orEmpty())
                }
                val contentLength = body?.contentLength() ?: -1L
                require(contentLength <= BackupCodec.MAX_BACKUP_BYTES) {
                    "Ukuran file cadangan melebihi batas 20 MB."
                }
                val bytes = body?.bytes() ?: ByteArray(0)
                require(bytes.size <= BackupCodec.MAX_BACKUP_BYTES) {
                    "Ukuran file cadangan melebihi batas 20 MB."
                }
                Result.success(bytes.toString(Charsets.UTF_8))
            }
        } catch (e: DriveAuthExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Gagal mengunduh file cadangan dari Google Drive.", e))
        }
    }

    suspend fun deleteBackupFile(accessToken: String, fileId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(accessToken.isNotBlank()) { "Token akses Google Drive tidak tersedia." }
            val safeId = fileId.trim()
            require(SAFE_DRIVE_FILE_ID.matches(safeId)) { "ID file Google Drive tidak valid." }

            val url = DRIVE_FILES_URL.toHttpUrl().newBuilder()
                .addPathSegment(safeId)
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful && response.code != 204) {
                    handleHttpErrors(response.code, response.body?.string().orEmpty())
                }
                Result.success(Unit)
            }
        } catch (e: DriveAuthExpiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(IOException(e.message ?: "Gagal menghapus file cadangan dari Google Drive.", e))
        }
    }

    private fun ensureBackupFolder(accessToken: String): String? {
        val searchUrl = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter(
                "q",
                "name = '$BACKUP_FOLDER_NAME' and mimeType = '$FOLDER_MIME' and trashed = false"
            )
            .addQueryParameter("pageSize", "1")
            .addQueryParameter("fields", "files(id,name)")
            .build()

        val searchRequest = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        client.newCall(searchRequest).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            handleHttpErrors(response.code, bodyText)
            val files = JSONObject(bodyText).optJSONArray("files")
            if (files != null && files.length() > 0) {
                val existingId = files.optJSONObject(0)?.optString("id", "").orEmpty()
                if (SAFE_DRIVE_FILE_ID.matches(existingId)) {
                    return existingId
                }
            }
        }

        val createBody = JSONObject().apply {
            put("name", BACKUP_FOLDER_NAME)
            put("mimeType", FOLDER_MIME)
        }.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())

        val createUrl = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("fields", "id")
            .build()

        val createRequest = Request.Builder()
            .url(createUrl)
            .header("Authorization", "Bearer $accessToken")
            .post(createBody)
            .build()

        client.newCall(createRequest).execute().use { response ->
            val bodyText = response.body?.string().orEmpty()
            handleHttpErrors(response.code, bodyText)
            val id = JSONObject(bodyText).optString("id", "")
            return id.takeIf { SAFE_DRIVE_FILE_ID.matches(it) }
        }
    }

    private fun handleHttpErrors(code: Int, responseBody: String) {
        if (code in 200..299) return
        if (code == 401) {
            throw DriveAuthExpiredException("Sesi izin Google Drive berakhir. Silakan ulangi otorisasi.")
        }
        val apiMsg = try {
            JSONObject(responseBody).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        val friendly = when (code) {
            403 -> if (apiMsg.contains("has not been used", ignoreCase = true) ||
                apiMsg.contains("disabled", ignoreCase = true)
            ) {
                "Google Drive API belum aktif di proyek Google Cloud. Aktifkan Google Drive API atau gunakan Export/Import File HP."
            } else {
                "Akses Google Drive ditolak ($code). Pastikan izin Google Drive disetujui."
            }
            404 -> "File cadangan tidak ditemukan di Google Drive."
            in 500..599 -> "Server Google Drive sedang sibuk ($code). Coba beberapa saat lagi."
            else -> "Gagal terhubung ke Google Drive (Kode $code)."
        }
        throw IOException(friendly)
    }
}
