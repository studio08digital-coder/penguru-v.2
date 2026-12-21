package com.example.data

import com.example.ui.GradebookSnapshot
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class RestoreMode(val label: String, val subtitle: String) {
    MERGE(
        label = "Gabungkan Data (Aman)",
        subtitle = "Menambahkan data baru dan memperbarui data yang cocok tanpa menghapus data lain di HP ini."
    ),
    REPLACE_ALL(
        label = "Timpa Semua Data",
        subtitle = "Menghapus data lama di akun ini lalu menggantinya persis dengan isi file cadangan (cocok saat pindah HP)."
    )
}

data class BackupSummary(
    val exportedAtMillis: Long,
    val exportedByEmail: String,
    val appVersionLabel: String,
    val studentCount: Int,
    val assessmentCount: Int,
    val gradeCount: Int,
    val attendanceCount: Int,
    val journalCount: Int,
    val scheduleCount: Int,
    val alarmCount: Int,
    val hasGeneralSettings: Boolean,
    val hasBellSchedule: Boolean,
    val hasHolidayConfig: Boolean
) {
    val totalRecords: Int
        get() = studentCount + assessmentCount + gradeCount + attendanceCount + journalCount + scheduleCount + alarmCount

    val formattedExportTime: String
        get() = if (exportedAtMillis > 0L) {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID")).format(Date(exportedAtMillis))
        } else {
            "Tidak diketahui"
        }
}

data class ParsedBackupPayload(
    val schemaVersion: Int,
    val exportedAtMillis: Long,
    val exportedByEmail: String,
    val students: List<Student>,
    val assessments: List<Assessment>,
    val grades: List<GradeRecord>,
    val journals: List<TeacherJournal>,
    val attendance: List<AttendanceRecord>,
    val schedules: List<TeachingSchedule>,
    val alarms: List<TeacherAlarm>,
    val generalSettings: GeneralSettings?,
    val bellSchedule: BellScheduleConfig?,
    val holidayConfig: HolidayConfig?
) {
    val summary: BackupSummary
        get() = BackupSummary(
            exportedAtMillis = exportedAtMillis,
            exportedByEmail = exportedByEmail,
            appVersionLabel = "PenGuru v$schemaVersion",
            studentCount = students.size,
            assessmentCount = assessments.size,
            gradeCount = grades.size,
            attendanceCount = attendance.size,
            journalCount = journals.size,
            scheduleCount = schedules.size,
            alarmCount = alarms.size,
            hasGeneralSettings = generalSettings != null,
            hasBellSchedule = bellSchedule != null,
            hasHolidayConfig = holidayConfig != null
        )
}

data class RestoreStats(
    val studentsRestored: Int,
    val assessmentsRestored: Int,
    val gradesRestored: Int,
    val attendanceRestored: Int,
    val journalsRestored: Int,
    val schedulesRestored: Int,
    val alarmsRestored: Int,
    val settingsRestored: Int
) {
    val totalRecords: Int
        get() = studentsRestored + assessmentsRestored + gradesRestored +
            attendanceRestored + journalsRestored + schedulesRestored + alarmsRestored
}

object BackupCodec {
    const val CURRENT_SCHEMA_VERSION = 1
    const val APP_SIGNATURE = "PenGuru"
    const val MAX_BACKUP_BYTES = 20 * 1024 * 1024 // 20 MB guard
    private val SAFE_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,64}$")
    private val DATE_KEY_REGEX = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")

    fun suggestBackupFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
        return "PenGuru_Backup_$stamp.json"
    }

    fun exportSnapshotToJson(
        snapshot: GradebookSnapshot,
        accountEmail: String,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): String {
        val root = JSONObject().apply {
            put("app", APP_SIGNATURE)
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("exportedAtMillis", exportedAtMillis)
            put("exportedByEmail", accountEmail.trim().take(120))

            put("students", JSONArray().apply {
                snapshot.students.forEach { s ->
                    put(
                        JSONObject().apply {
                            put("id", sanitizeDocId(s.id))
                            put("name", s.name.trim().take(100))
                            put("nis", s.nis.trim().take(40))
                            put("className", s.className.trim().ifBlank { "Kelas A" }.take(50))
                            put("orderIndex", s.orderIndex.coerceIn(0L, 100000L))
                        }
                    )
                }
            })

            put("assessments", JSONArray().apply {
                snapshot.assessments.forEach { a ->
                    put(
                        JSONObject().apply {
                            put("id", sanitizeDocId(a.id))
                            put("title", a.title.trim().take(80))
                            put("description", a.description.trim().take(150))
                            put("category", a.categoryEnum.name)
                            put("scaleType", a.scaleTypeEnum.name)
                            put("criteriaLabels", JSONArray(a.criteriaLabels.take(10).map { it.trim().take(60) }))
                            put("weight", a.weight.coerceIn(0.0, 100.0))
                            put("kkm", a.kkm.coerceIn(0.0, 100.0))
                            put("className", a.className.trim().take(50))
                            put("orderIndex", a.orderIndex.coerceIn(0L, 100000L))
                        }
                    )
                }
            })

            put("grades", JSONArray().apply {
                snapshot.grades.forEach { g ->
                    put(
                        JSONObject().apply {
                            put("assessmentId", sanitizeDocId(g.assessmentId))
                            put("studentId", sanitizeDocId(g.studentId))
                            put("rawValue", g.rawValue.trim().take(100))
                            put("normalizedScore", g.normalizedScore.coerceIn(0.0, 100.0))
                            put("notes", g.notes.trim().take(200))
                        }
                    )
                }
            })

            put("journals", JSONArray().apply {
                snapshot.journals.forEach { j ->
                    put(
                        JSONObject().apply {
                            put("id", sanitizeDocId(j.id))
                            put("dateMillis", j.dateMillis.coerceIn(1L, 4102444800000L))
                            put("className", j.className.trim().take(50))
                            put("lessonHour", j.lessonHour.trim().take(30))
                            put("material", j.material.trim().take(200))
                            put("activity", j.activity.trim().take(1500))
                            put("activityPhotos", JSONArray(j.activityPhotos.take(2)))
                            put("notes", j.notes.trim().take(1500))
                            put("notesPhotos", JSONArray(j.notesPhotos.take(2)))
                        }
                    )
                }
            })

            put("attendance", JSONArray().apply {
                snapshot.attendance.forEach { r ->
                    put(
                        JSONObject().apply {
                            put("dateKey", r.dateKey.trim().take(10))
                            put("dateMillis", r.dateMillis.coerceIn(1L, 4102444800000L))
                            put("className", r.className.trim().ifBlank { "Kelas A" }.take(50))
                            put("studentId", sanitizeDocId(r.studentId))
                            put("studentName", r.studentName.trim().ifBlank { "Siswa" }.take(100))
                            put("status", r.statusEnum.name)
                            put("notes", r.notes.trim().take(200))
                        }
                    )
                }
            })

            put("schedules", JSONArray().apply {
                snapshot.schedules.forEach { sc ->
                    put(
                        JSONObject().apply {
                            put("id", sanitizeDocId(sc.id))
                            put("dayOfWeek", sc.dayOfWeek.coerceIn(1, 7))
                            put("className", sc.className.trim().take(50))
                            put("lessonHour", sc.lessonHour.trim().take(30))
                            put("startPeriod", sc.resolvedStartPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS))
                            put("endPeriod", sc.resolvedEndPeriod.coerceIn(sc.resolvedStartPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS), BellScheduleConfig.MAX_ALLOWED_PERIODS))
                            put("subject", sc.subject.trim().take(80))
                            put("reminderHour", sc.reminderHour.coerceIn(0, 23))
                            put("reminderMinute", sc.reminderMinute.coerceIn(0, 59))
                            put("reminderEnabled", sc.reminderEnabled)
                            put("notes", sc.notes.trim().take(200))
                        }
                    )
                }
            })

            put("alarms", JSONArray().apply {
                snapshot.alarms.forEach { al ->
                    put(
                        JSONObject().apply {
                            put("id", sanitizeDocId(al.id))
                            put("title", al.title.trim().take(80))
                            put("category", al.categoryEnum.name)
                            put("hour", al.hour.coerceIn(0, 23))
                            put("minute", al.minute.coerceIn(0, 59))
                            put("activeDays", JSONArray(al.sortedActiveDays))
                            put("enabled", al.enabled)
                            put("snoozeMinutes", al.safeSnoozeMinutes)
                            put("soundUri", al.soundUri.trim().take(500))
                            put("soundTitle", al.displaySoundTitle.take(100))
                            put("skipHolidays", al.skipHolidays)
                            put("vibrate", al.vibrate)
                            put("notes", al.notes.trim().take(150))
                        }
                    )
                }
            })

            val gs = snapshot.generalSettings
            if (gs.isSaved || gs.schoolName.isNotBlank() || gs.teacherName.isNotBlank() || gs.effectiveAssignments.isNotEmpty()) {
                put("generalSettings", JSONObject().apply {
                    put("schoolName", gs.schoolName.trim().take(120))
                    put("schoolIdentifier", gs.schoolIdentifier.trim().take(40))
                    put("schoolAddress", gs.schoolAddress.trim().take(250))
                    put("logoBase64", gs.logoBase64.trim().take(150000))
                    put("principalName", gs.principalName.trim().take(100))
                    put("principalNip", gs.principalNip.trim().take(40))
                    put("teacherName", gs.teacherName.trim().take(100))
                    put("teacherNip", gs.teacherNip.trim().take(40))
                    put("subjectTaught", gs.subjectTaught.trim().take(100))
                    put("classesTaught", gs.classesTaught.trim().take(150))
                    put("subjectAssignments", JSONArray(gs.toSubjectAssignmentsStorageList()))
                    put("academicYear", gs.academicYear.trim().take(25))
                    put("semester", gs.semester.trim().take(25))
                })
            }

            val bell = snapshot.bellSchedule
            put("bellSchedule", JSONObject().apply {
                put("maxPeriods", bell.safeMaxPeriods)
                put("periodSlots", JSONArray(bell.toPeriodStorageList()))
                put("breakSlots", JSONArray(bell.toBreakStorageList()))
                put("dayOverrides", JSONArray(bell.toDayOverridesStorageList()))
            })

            val holiday = snapshot.holidayConfig
            put("holidayConfig", JSONObject().apply {
                put("weeklyOffDays", JSONArray(holiday.sortedWeeklyOffDays))
                put("entries", JSONArray(holiday.toEntriesStorageList()))
            })
        }
        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): Result<ParsedBackupPayload> {
        return try {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty()) { "File cadangan kosong." }
            require(trimmed.toByteArray(Charsets.UTF_8).size <= MAX_BACKUP_BYTES) {
                "Ukuran file cadangan melebihi batas maksimal 20 MB."
            }
            val root = JSONObject(trimmed)
            val appName = root.optString("app", "")
            require(appName.equals(APP_SIGNATURE, ignoreCase = true) || root.has("students") || root.has("assessments")) {
                "Format file bukan cadangan PenGuru yang valid."
            }
            val schemaVersion = root.optInt("schemaVersion", 1).coerceAtLeast(1)
            val exportedAtMillis = root.optLong("exportedAtMillis", 0L).coerceAtLeast(0L)
            val exportedByEmail = root.optString("exportedByEmail", "").trim().take(120)

            val students = parseStudents(root.optJSONArray("students"))
            val assessments = parseAssessments(root.optJSONArray("assessments"))
            val grades = parseGrades(root.optJSONArray("grades"))
            val journals = parseJournals(root.optJSONArray("journals"))
            val attendance = parseAttendance(root.optJSONArray("attendance"))
            val schedules = parseSchedules(root.optJSONArray("schedules"))
            val alarms = parseAlarms(root.optJSONArray("alarms"))
            val generalSettings = parseGeneralSettings(root.optJSONObject("generalSettings"))
            val bellSchedule = parseBellSchedule(root.optJSONObject("bellSchedule"))
            val holidayConfig = parseHolidayConfig(root.optJSONObject("holidayConfig"))

            val payload = ParsedBackupPayload(
                schemaVersion = schemaVersion,
                exportedAtMillis = exportedAtMillis,
                exportedByEmail = exportedByEmail,
                students = students,
                assessments = assessments,
                grades = grades,
                journals = journals,
                attendance = attendance,
                schedules = schedules,
                alarms = alarms,
                generalSettings = generalSettings,
                bellSchedule = bellSchedule,
                holidayConfig = holidayConfig
            )
            Result.success(payload)
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException(e.message ?: "Gagal membaca file cadangan JSON."))
        }
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(64)
        return if (cleaned.isNotEmpty() && SAFE_DOC_ID_REGEX.matches(cleaned)) {
            cleaned
        } else {
            "id_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        }
    }

    private fun sanitizeNullableDocId(raw: String): String? {
        val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(64)
        return cleaned.takeIf { it.isNotEmpty() && SAFE_DOC_ID_REGEX.matches(it) }
    }

    private fun JSONArray?.toStringList(maxItems: Int, maxLen: Int): List<String> {
        if (this == null) return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until minOf(length(), maxItems)) {
            val s = optString(i, "").trim()
            if (s.isNotEmpty() && s.length <= maxLen) {
                result.add(s)
            }
        }
        return result
    }

    private fun JSONArray?.toIntList(minVal: Int, maxVal: Int, maxItems: Int): List<Int> {
        if (this == null) return emptyList()
        val result = mutableListOf<Int>()
        for (i in 0 until minOf(length(), maxItems)) {
            val value = optInt(i, Int.MIN_VALUE)
            if (value in minVal..maxVal) {
                result.add(value)
            }
        }
        return result.distinct().sorted()
    }

    private fun parseStudents(arr: JSONArray?): List<Student> {
        if (arr == null) return emptyList()
        val list = mutableListOf<Student>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim().take(100)
            if (name.isEmpty()) continue
            val id = sanitizeDocId(obj.optString("id", ""))
            if (!seenIds.add(id)) continue
            list.add(
                Student(
                    id = id,
                    name = name,
                    nis = obj.optString("nis", "").trim().take(40),
                    className = obj.optString("className", "Kelas A").trim().ifBlank { "Kelas A" }.take(50),
                    orderIndex = obj.optLong("orderIndex", i.toLong()).coerceIn(0L, 100000L)
                )
            )
        }
        return list
    }

    private fun parseAssessments(arr: JSONArray?): List<Assessment> {
        if (arr == null) return emptyList()
        val list = mutableListOf<Assessment>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim().take(80)
            if (title.isEmpty()) continue
            val id = sanitizeDocId(obj.optString("id", ""))
            if (!seenIds.add(id)) continue
            val category = AssessmentCategory.fromRaw(obj.optString("category", AssessmentCategory.TUGAS.name))
            val scaleType = ScaleType.fromRaw(obj.optString("scaleType", ScaleType.SCALE_100.name))
            val criteria = obj.optJSONArray("criteriaLabels").toStringList(maxItems = 10, maxLen = 60)
            list.add(
                Assessment(
                    id = id,
                    title = title,
                    description = obj.optString("description", "").trim().take(150),
                    category = category.name,
                    scaleType = scaleType.name,
                    criteriaLabels = criteria,
                    weight = obj.optDouble("weight", 1.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 1.0,
                    kkm = obj.optDouble("kkm", 75.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 75.0,
                    className = obj.optString("className", "").trim().take(50),
                    orderIndex = obj.optLong("orderIndex", i.toLong()).coerceIn(0L, 100000L)
                )
            )
        }
        return list
    }

    private fun parseGrades(arr: JSONArray?): List<GradeRecord> {
        if (arr == null) return emptyList()
        val list = mutableListOf<GradeRecord>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val assessmentId = sanitizeNullableDocId(obj.optString("assessmentId", "")) ?: continue
            val studentId = sanitizeNullableDocId(obj.optString("studentId", "")) ?: continue
            val gradeId = GradebookRepository.gradeDocumentId(assessmentId, studentId)
            if (gradeId.length > 128 || !seenIds.add(gradeId)) continue
            val score = obj.optDouble("normalizedScore", 0.0).takeIf { !it.isNaN() }?.coerceIn(0.0, 100.0) ?: 0.0
            list.add(
                GradeRecord(
                    id = gradeId,
                    assessmentId = assessmentId,
                    studentId = studentId,
                    rawValue = obj.optString("rawValue", "").trim().take(100),
                    normalizedScore = score,
                    notes = obj.optString("notes", "").trim().take(200)
                )
            )
        }
        return list
    }

    private fun parseJournals(arr: JSONArray?): List<TeacherJournal> {
        if (arr == null) return emptyList()
        val list = mutableListOf<TeacherJournal>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val className = obj.optString("className", "").trim().take(50)
            val lessonHour = obj.optString("lessonHour", "").trim().take(30)
            val material = obj.optString("material", "").trim().take(200)
            if (className.isEmpty() || lessonHour.isEmpty() || material.isEmpty()) continue
            val id = sanitizeDocId(obj.optString("id", ""))
            if (!seenIds.add(id)) continue
            val dateMillis = obj.optLong("dateMillis", System.currentTimeMillis()).coerceIn(1L, 4102444800000L)
            list.add(
                TeacherJournal(
                    id = id,
                    dateMillis = dateMillis,
                    className = className,
                    lessonHour = lessonHour,
                    material = material,
                    activity = obj.optString("activity", "").trim().take(1500),
                    activityPhotos = obj.optJSONArray("activityPhotos").toStringList(maxItems = 2, maxLen = 150000),
                    notes = obj.optString("notes", "").trim().take(1500),
                    notesPhotos = obj.optJSONArray("notesPhotos").toStringList(maxItems = 2, maxLen = 150000)
                )
            )
        }
        return list
    }

    private fun parseAttendance(arr: JSONArray?): List<AttendanceRecord> {
        if (arr == null) return emptyList()
        val list = mutableListOf<AttendanceRecord>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val dateKey = obj.optString("dateKey", "").trim()
            if (!DATE_KEY_REGEX.matches(dateKey)) continue
            val studentId = sanitizeNullableDocId(obj.optString("studentId", "")) ?: continue
            val docId = GradebookRepository.attendanceDocumentId(dateKey, studentId)
            if (docId.length > 128 || !seenIds.add(docId)) continue
            val status = AttendanceStatus.fromRaw(obj.optString("status", AttendanceStatus.HADIR.name))
            val dateMillis = obj.optLong("dateMillis", HolidayEntry.dateKeyToMillis(dateKey) ?: System.currentTimeMillis())
                .coerceIn(1L, 4102444800000L)
            list.add(
                AttendanceRecord(
                    id = docId,
                    dateKey = dateKey,
                    dateMillis = dateMillis,
                    className = obj.optString("className", "Kelas A").trim().ifBlank { "Kelas A" }.take(50),
                    studentId = studentId,
                    studentName = obj.optString("studentName", "Siswa").trim().ifBlank { "Siswa" }.take(100),
                    status = status.name,
                    notes = obj.optString("notes", "").trim().take(200)
                )
            )
        }
        return list
    }

    private fun parseSchedules(arr: JSONArray?): List<TeachingSchedule> {
        if (arr == null) return emptyList()
        val list = mutableListOf<TeachingSchedule>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val className = obj.optString("className", "").trim().take(50)
            if (className.isEmpty()) continue
            val id = sanitizeDocId(obj.optString("id", ""))
            if (!seenIds.add(id)) continue
            val startP = obj.optInt("startPeriod", 1).coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)
            val endP = obj.optInt("endPeriod", startP).coerceIn(startP, BellScheduleConfig.MAX_ALLOWED_PERIODS)
            val lessonHour = obj.optString("lessonHour", "").trim()
                .ifBlank { BellScheduleConfig.formatPeriodRangeLabel(startP, endP) }
                .take(30)
            list.add(
                TeachingSchedule(
                    id = id,
                    dayOfWeek = obj.optInt("dayOfWeek", 1).coerceIn(1, 7),
                    className = className,
                    lessonHour = lessonHour,
                    startPeriod = startP,
                    endPeriod = endP,
                    subject = obj.optString("subject", "").trim().take(80),
                    reminderHour = obj.optInt("reminderHour", 8).coerceIn(0, 23),
                    reminderMinute = obj.optInt("reminderMinute", 30).coerceIn(0, 59),
                    reminderEnabled = obj.optBoolean("reminderEnabled", true),
                    notes = obj.optString("notes", "").trim().take(200)
                )
            )
        }
        return list
    }

    private fun parseAlarms(arr: JSONArray?): List<TeacherAlarm> {
        if (arr == null) return emptyList()
        val list = mutableListOf<TeacherAlarm>()
        val seenIds = mutableSetOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title", "").trim().take(80)
            if (title.isEmpty()) continue
            val id = sanitizeDocId(obj.optString("id", ""))
            if (!seenIds.add(id)) continue
            val category = AlarmCategory.fromRaw(obj.optString("category", AlarmCategory.LAINNYA.name))
            val days = obj.optJSONArray("activeDays").toIntList(1, 7, 7)
            list.add(
                TeacherAlarm(
                    id = id,
                    title = title,
                    category = category.name,
                    hour = obj.optInt("hour", 6).coerceIn(0, 23),
                    minute = obj.optInt("minute", 30).coerceIn(0, 59),
                    activeDays = days,
                    enabled = obj.optBoolean("enabled", true),
                    snoozeMinutes = obj.optInt("snoozeMinutes", 10).coerceIn(1, 60),
                    soundUri = obj.optString("soundUri", "").trim().take(500),
                    soundTitle = obj.optString("soundTitle", "Default Alarm HP").trim()
                        .ifBlank { "Default Alarm HP" }.take(100),
                    skipHolidays = obj.optBoolean("skipHolidays", true),
                    vibrate = obj.optBoolean("vibrate", true),
                    notes = obj.optString("notes", "").trim().take(150)
                )
            )
        }
        return list
    }

    private fun parseGeneralSettings(obj: JSONObject?): GeneralSettings? {
        if (obj == null) return null
        val assignmentStrings = obj.optJSONArray("subjectAssignments").toStringList(
            maxItems = GeneralSettings.MAX_SUBJECT_ASSIGNMENTS,
            maxLen = 400
        )
        val parsedAssignments = assignmentStrings.mapNotNull { SubjectAssignment.fromStorageString(it) }
        return GeneralSettings(
            schoolName = obj.optString("schoolName", "").trim().take(120),
            schoolIdentifier = obj.optString("schoolIdentifier", "").trim().take(40),
            schoolAddress = obj.optString("schoolAddress", "").trim().take(250),
            logoBase64 = obj.optString("logoBase64", "").trim().take(150000),
            principalName = obj.optString("principalName", "").trim().take(100),
            principalNip = obj.optString("principalNip", "").trim().take(40),
            teacherName = obj.optString("teacherName", "").trim().take(100),
            teacherNip = obj.optString("teacherNip", "").trim().take(40),
            subjectTaught = obj.optString("subjectTaught", "").trim().take(100),
            classesTaught = obj.optString("classesTaught", "").trim().take(150),
            subjectAssignments = parsedAssignments,
            academicYear = obj.optString("academicYear", "").trim().take(25),
            semester = obj.optString("semester", "").trim().take(25),
            isSaved = true
        )
    }

    private fun parseBellSchedule(obj: JSONObject?): BellScheduleConfig? {
        if (obj == null) return null
        val doc = BellScheduleSettingsDoc(
            maxPeriods = obj.optInt("maxPeriods", 10).coerceIn(1, BellScheduleConfig.MAX_ALLOWED_PERIODS),
            periodSlots = obj.optJSONArray("periodSlots").toStringList(maxItems = 12, maxLen = 40),
            breakSlots = obj.optJSONArray("breakSlots").toStringList(maxItems = 5, maxLen = 80),
            dayOverrides = obj.optJSONArray("dayOverrides").toStringList(maxItems = 7, maxLen = 1000)
        )
        return BellScheduleConfig.fromDoc(doc)
    }

    private fun parseHolidayConfig(obj: JSONObject?): HolidayConfig? {
        if (obj == null) return null
        val doc = HolidaySettingsDoc(
            weeklyOffDays = obj.optJSONArray("weeklyOffDays").toIntList(1, 7, 7),
            entries = obj.optJSONArray("entries").toStringList(maxItems = HolidayConfig.MAX_HOLIDAY_ENTRIES, maxLen = 300)
        )
        return HolidayConfig.fromDoc(doc)
    }
}
