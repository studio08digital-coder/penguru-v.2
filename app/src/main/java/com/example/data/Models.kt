package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import java.util.Locale

enum class AssessmentCategory(val label: String, val shortLabel: String, val defaultPrefix: String) {
    TUGAS("Tugas", "Tugas", "Tugas"),
    UH("Ulangan Harian", "UH", "UH"),
    UTS("Ujian Tengah Semester", "UTS", "UTS"),
    UAS("Ujian Akhir Semester", "UAS", "UAS"),
    LAINNYA("Lainnya", "Lain", "Nilai");

    companion object {
        fun fromRaw(raw: String): AssessmentCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TUGAS
    }
}

enum class ScaleType(val label: String, val shortLabel: String, val helperHint: String) {
    SCALE_100(
        label = "Rentang 0 – 100",
        shortLabel = "0–100",
        helperHint = "Input nilai langsung dalam rentang 0 sampai 100"
    ),
    SCALE_1_5(
        label = "Skala 1 – 5",
        shortLabel = "Skala 1–5",
        helperHint = "Nilai 1 s.d. 5 otomatis dikonversi ke rentang 100 (1=20, 2=40, 3=60, 4=80, 5=100)"
    ),
    CHECKLIST_YES_NO(
        label = "Checklist Ya / Tidak",
        shortLabel = "Ya/Tidak",
        helperHint = "Centang Ya (100) atau Tidak (0) untuk penilaian cepat"
    ),
    CHECKLIST_CRITERIA(
        label = "Checklist Indikator",
        shortLabel = "Indikator",
        helperHint = "Centang beberapa indikator penilaian, otomatis dikonversi ke skala 100"
    ),
    GRADE_LETTER(
        label = "Predikat Huruf (A–E)",
        shortLabel = "Huruf A–E",
        helperHint = "Pilih predikat A (95), B (82), C (70), D (55), E (40)"
    );

    companion object {
        fun fromRaw(raw: String): ScaleType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SCALE_100
    }
}

@Keep
@IgnoreExtraProperties
data class Student(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val nis: String = "",
    val className: String = "Kelas A",
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Assessment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = AssessmentCategory.TUGAS.name,
    val scaleType: String = ScaleType.SCALE_100.name,
    val criteriaLabels: List<String> = emptyList(),
    val weight: Double = 1.0,
    val kkm: Double = 75.0,
    val className: String = "",
    val orderIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: AssessmentCategory get() = AssessmentCategory.fromRaw(category)
    val scaleTypeEnum: ScaleType get() = ScaleType.fromRaw(scaleType)
    val displayTitle: String
        get() = if (description.isNotBlank()) "$title — $description" else title
}

@Keep
@IgnoreExtraProperties
data class GradeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val assessmentId: String = "",
    val studentId: String = "",
    val rawValue: String = "",
    val normalizedScore: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TeacherJournal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateMillis: Long = 0L,
    val className: String = "",
    val lessonHour: String = "",
    val material: String = "",
    val activity: String = "",
    val activityPhotos: List<String> = emptyList(),
    val notes: String = "",
    val notesPhotos: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val totalPhotoCount: Int get() = activityPhotos.size + notesPhotos.size
}

enum class AttendanceStatus(val label: String, val shortCode: String, val compactLabel: String) {
    HADIR("Hadir", "H", "Hadir"),
    TERLAMBAT("Terlambat", "T", "Telat"),
    IZIN("Izin", "I", "Izin"),
    SAKIT("Sakit", "S", "Sakit"),
    ALPHA("Alpha", "A", "Alpha");

    companion object {
        fun fromRaw(raw: String): AttendanceStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HADIR
    }
}

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dateKey: String = "",
    val dateMillis: Long = 0L,
    val className: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val status: String = AttendanceStatus.HADIR.name,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: AttendanceStatus get() = AttendanceStatus.fromRaw(status)
}

data class JournalAttendanceSummary(
    val dateKey: String,
    val className: String,
    val totalStudents: Int,
    val recordedCount: Int,
    val hadirCount: Int,
    val alphaCount: Int,
    val izinCount: Int,
    val sakitCount: Int,
    val terlambatCount: Int,
    val records: List<AttendanceRecord>
) {
    val hasData: Boolean get() = recordedCount > 0
    val highlightDetails: List<AttendanceRecord>
        get() = records.filter { it.statusEnum != AttendanceStatus.HADIR || it.notes.isNotBlank() }
            .sortedWith(compareBy<AttendanceRecord> { it.statusEnum.ordinal }.thenBy { it.studentName.lowercase() })
}

enum class ScheduleDay(
    val isoDay: Int,
    val label: String,
    val shortLabel: String,
    val calendarDay: Int
) {
    SENIN(1, "Senin", "Sen", Calendar.MONDAY),
    SELASA(2, "Selasa", "Sel", Calendar.TUESDAY),
    RABU(3, "Rabu", "Rab", Calendar.WEDNESDAY),
    KAMIS(4, "Kamis", "Kam", Calendar.THURSDAY),
    JUMAT(5, "Jumat", "Jum", Calendar.FRIDAY),
    SABTU(6, "Sabtu", "Sab", Calendar.SATURDAY),
    MINGGU(7, "Minggu", "Min", Calendar.SUNDAY);

    companion object {
        fun fromIsoDay(isoDay: Int): ScheduleDay =
            entries.firstOrNull { it.isoDay == isoDay } ?: SENIN

        fun fromDateMillis(dateMillis: Long): ScheduleDay {
            val cal = Calendar.getInstance().apply {
                timeInMillis = if (dateMillis > 0L) dateMillis else System.currentTimeMillis()
            }
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            return entries.firstOrNull { it.calendarDay == dow } ?: SENIN
        }
    }
}

@Keep
@IgnoreExtraProperties
data class TeachingSchedule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val dayOfWeek: Int = 1,
    val className: String = "",
    val lessonHour: String = "",
    val startPeriod: Int = -1,
    val endPeriod: Int = -1,
    val subject: String = "",
    val reminderHour: Int = 8,
    val reminderMinute: Int = 30,
    val reminderEnabled: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val dayEnum: ScheduleDay get() = ScheduleDay.fromIsoDay(dayOfWeek)
    val formattedReminderTime: String
        get() = String.format(Locale.US, "%02d:%02d", reminderHour.coerceIn(0, 23), reminderMinute.coerceIn(0, 59))

    val resolvedStartPeriod: Int
        get() = BellScheduleConfig.parsePeriodRange(lessonHour, startPeriod, endPeriod).first

    val resolvedEndPeriod: Int
        get() = BellScheduleConfig.parsePeriodRange(lessonHour, startPeriod, endPeriod).second

    val formattedPeriodLabel: String
        get() = BellScheduleConfig.formatPeriodRangeLabel(resolvedStartPeriod, resolvedEndPeriod)

    fun clockRangeText(bellSchedule: BellScheduleConfig): String =
        bellSchedule.forDay(dayOfWeek).clockRangeForPeriods(resolvedStartPeriod, resolvedEndPeriod)

    fun durationLabel(bellSchedule: BellScheduleConfig): String {
        val mins = bellSchedule.forDay(dayOfWeek).totalDurationMinutesForRange(resolvedStartPeriod, resolvedEndPeriod)
        return if (mins > 0) BellScheduleConfig.formatDuration(mins) else ""
    }
}

@Keep
@IgnoreExtraProperties
data class BellScheduleSettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val maxPeriods: Int = 10,
    val periodSlots: List<String> = emptyList(),
    val breakSlots: List<String> = emptyList(),
    val dayOverrides: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeneralSettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val schoolName: String = "",
    val schoolIdentifier: String = "",
    val schoolAddress: String = "",
    val logoBase64: String = "",
    val principalName: String = "",
    val principalNip: String = "",
    val teacherName: String = "",
    val teacherNip: String = "",
    val subjectTaught: String = "",
    val classesTaught: String = "",
    val subjectAssignments: List<String> = emptyList(),
    val academicYear: String = "",
    val semester: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SubjectAssignment(
    val subject: String = "",
    val classes: List<String> = emptyList()
) {
    fun toStorageString(): String {
        val cleanSubject = subject
            .replace("|", " ")
            .replace(";", " ")
            .trim()
            .take(80)
        val cleanClasses = classes
            .map { it.replace("|", " ").replace(";", " ").trim().take(50) }
            .filter { it.isNotEmpty() }
            .distinct()
        return "$cleanSubject|${cleanClasses.joinToString(";")}".take(400)
    }

    companion object {
        fun fromStorageString(raw: String): SubjectAssignment? {
            val idx = raw.indexOf('|')
            if (idx < 0) {
                val subj = raw.trim().take(80)
                return if (subj.isNotEmpty()) SubjectAssignment(subj, emptyList()) else null
            }
            val subj = raw.substring(0, idx).trim().take(80)
            if (subj.isEmpty()) return null
            val classPart = raw.substring(idx + 1)
            val clsList = classPart
                .split(";")
                .map { it.trim().take(50) }
                .filter { it.isNotEmpty() }
                .distinct()
            return SubjectAssignment(subject = subj, classes = clsList)
        }
    }
}

data class GeneralSettings(
    val schoolName: String = "",
    val schoolIdentifier: String = "",
    val schoolAddress: String = "",
    val logoBase64: String = "",
    val principalName: String = "",
    val principalNip: String = "",
    val teacherName: String = "",
    val teacherNip: String = "",
    val subjectTaught: String = "",
    val classesTaught: String = "",
    val subjectAssignments: List<SubjectAssignment> = emptyList(),
    val academicYear: String = "",
    val semester: String = "",
    val isSaved: Boolean = false
) {
    val hasMadrasahHeader: Boolean
        get() = schoolName.isNotBlank() || schoolIdentifier.isNotBlank() || schoolAddress.isNotBlank() || logoBase64.isNotBlank()

    val displayAcademicPeriod: String
        get() = listOfNotNull(
            academicYear.trim().takeIf { it.isNotEmpty() }?.let { "Tahun Ajaran $it" },
            semester.trim().takeIf { it.isNotEmpty() }?.let { "Semester $it" }
        ).joinToString(" • ")

    /**
     * Effective list of subject -> classes mappings.
     * Falls back seamlessly to legacy comma-separated [subjectTaught] / [classesTaught] if needed.
     */
    val effectiveAssignments: List<SubjectAssignment>
        get() {
            val explicit = subjectAssignments
                .map { it.copy(subject = it.subject.trim(), classes = it.classes.map { c -> c.trim() }.filter { c -> c.isNotEmpty() }.distinct()) }
                .filter { it.subject.isNotEmpty() }
            if (explicit.isNotEmpty()) return explicit
            val legacySubjects = subjectTaught.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (legacySubjects.isEmpty()) return emptyList()
            val legacyClasses = classesTaught.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            return legacySubjects.map { SubjectAssignment(subject = it, classes = legacyClasses) }
        }

    val allSubjects: List<String>
        get() = effectiveAssignments.map { it.subject }.distinct()

    val allAssignedClasses: List<String>
        get() {
            val fromAssignments = effectiveAssignments.flatMap { it.classes }.distinct()
            return if (fromAssignments.isNotEmpty()) fromAssignments
            else classesTaught.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }

    val displaySubjectsSummary: String
        get() = allSubjects.joinToString(", ").ifBlank { subjectTaught.trim() }

    val displayClassesSummary: String
        get() = allAssignedClasses.joinToString(", ").ifBlank { classesTaught.trim() }

    /**
     * Returns all subjects configured for [className] (case-insensitive), plus any subject whose
     * class checklist was left empty (applies to all classes).
     */
    fun subjectsForClass(className: String): List<String> {
        val cleanClass = className.trim()
        if (cleanClass.isEmpty()) return allSubjects
        val matched = effectiveAssignments
            .filter { assignment -> assignment.classes.any { it.equals(cleanClass, ignoreCase = true) } }
            .map { it.subject }
        val unassigned = effectiveAssignments
            .filter { it.classes.isEmpty() }
            .map { it.subject }
        return (matched + unassigned).filter { it.isNotBlank() }.distinct()
    }

    fun toSubjectAssignmentsStorageList(): List<String> =
        subjectAssignments
            .filter { it.subject.isNotBlank() }
            .take(MAX_SUBJECT_ASSIGNMENTS)
            .map { it.toStorageString() }

    fun resolvedTeacherName(fallback: String): String =
        teacherName.trim().ifBlank { fallback.trim().ifBlank { "Guru Pengampu" } }

    companion object {
        const val MAX_SUBJECT_ASSIGNMENTS = 15

        fun fromDoc(doc: GeneralSettingsDoc?): GeneralSettings {
            if (doc == null) return GeneralSettings()
            val parsedAssignments = doc.subjectAssignments
                .mapNotNull { SubjectAssignment.fromStorageString(it) }
                .take(MAX_SUBJECT_ASSIGNMENTS)
            return GeneralSettings(
                schoolName = doc.schoolName,
                schoolIdentifier = doc.schoolIdentifier,
                schoolAddress = doc.schoolAddress,
                logoBase64 = doc.logoBase64,
                principalName = doc.principalName,
                principalNip = doc.principalNip,
                teacherName = doc.teacherName,
                teacherNip = doc.teacherNip,
                subjectTaught = doc.subjectTaught,
                classesTaught = doc.classesTaught,
                subjectAssignments = parsedAssignments,
                academicYear = doc.academicYear,
                semester = doc.semester,
                isSaved = true
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class HolidaySettingsDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val weeklyOffDays: List<Int> = listOf(7),
    val entries: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class HolidayCategory(
    val label: String,
    val shortLabel: String
) {
    NASIONAL("Tanggal Merah / Libur Nasional", "Tanggal Merah"),
    SEMESTER("Libur Semester / Kenaikan", "Libur Semester"),
    KEGIATAN("Kegiatan Tertentu / Sekolah", "Kegiatan"),
    LAINNYA("Libur Lainnya", "Libur");

    companion object {
        fun fromRaw(raw: String): HolidayCategory =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: NASIONAL
    }
}

data class HolidayEntry(
    val id: String,
    val startDateKey: String,
    val endDateKey: String = startDateKey,
    val category: HolidayCategory = HolidayCategory.NASIONAL,
    val title: String,
    val notes: String = ""
) {
    val safeStartDateKey: String
        get() = startDateKey.trim().take(10)

    val safeEndDateKey: String
        get() {
            val s = safeStartDateKey
            val e = endDateKey.trim().take(10)
            return if (e.length == 10 && e >= s) e else s
        }

    val isDateRange: Boolean
        get() = safeEndDateKey > safeStartDateKey

    fun matchesDateKey(dateKey: String): Boolean {
        val s = safeStartDateKey
        val e = safeEndDateKey
        if (s.length != 10) return false
        return dateKey >= s && dateKey <= e
    }

    fun formattedDateRange(): String {
        val startFormatted = formatDateKeyShort(safeStartDateKey)
        return if (!isDateRange) {
            startFormatted
        } else {
            "$startFormatted – ${formatDateKeyShort(safeEndDateKey)}"
        }
    }

    fun toStorageString(): String {
        val cleanId = id.replace("|", "").trim().ifBlank { "h${System.currentTimeMillis()}" }.take(24)
        val cleanStart = safeStartDateKey
        val cleanEnd = safeEndDateKey
        val cleanTitle = title.replace("|", " ").trim().take(80)
        val cleanNotes = notes.replace("|", " ").trim().take(120)
        return "$cleanId|$cleanStart|$cleanEnd|${category.name}|$cleanTitle|$cleanNotes".take(300)
    }

    companion object {
        private val INDONESIAN_MONTHS_SHORT = arrayOf(
            "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
            "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
        )

        fun formatDateKeyShort(dateKey: String): String {
            val parts = dateKey.split("-")
            if (parts.size != 3) return dateKey
            val year = parts[0].toIntOrNull() ?: return dateKey
            val month = parts[1].toIntOrNull()?.coerceIn(1, 12) ?: return dateKey
            val day = parts[2].toIntOrNull()?.coerceIn(1, 31) ?: return dateKey
            return "$day ${INDONESIAN_MONTHS_SHORT[month - 1]} $year"
        }

        fun dateKeyToMillis(dateKey: String): Long? {
            val parts = dateKey.split("-")
            if (parts.size != 3) return null
            val year = parts[0].toIntOrNull() ?: return null
            val month = parts[1].toIntOrNull()?.coerceIn(1, 12) ?: return null
            val day = parts[2].toIntOrNull()?.coerceIn(1, 31) ?: return null
            return Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month - 1)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        fun fromStorageString(raw: String): HolidayEntry? {
            val parts = raw.split("|", limit = 6)
            if (parts.size < 5) return null
            val id = parts[0].trim().take(24)
            val start = parts[1].trim().take(10)
            val end = parts[2].trim().take(10).ifBlank { start }
            val cat = HolidayCategory.fromRaw(parts[3])
            val title = parts[4].trim().take(80)
            val notes = parts.getOrNull(5)?.trim()?.take(120).orEmpty()
            if (id.isEmpty() || start.length != 10 || title.isEmpty()) return null
            val safeEnd = if (end.length == 10 && end >= start) end else start
            return HolidayEntry(
                id = id,
                startDateKey = start,
                endDateKey = safeEnd,
                category = cat,
                title = title,
                notes = notes
            )
        }
    }
}

data class HolidayMatch(
    val dateKey: String,
    val matchedEntries: List<HolidayEntry>,
    val weeklyOffDay: ScheduleDay?
) {
    val isCustomHoliday: Boolean get() = matchedEntries.isNotEmpty()
    val isWeeklyOff: Boolean get() = weeklyOffDay != null

    val categoryBadge: String
        get() = matchedEntries.firstOrNull()?.category?.shortLabel ?: "Libur Pekan"

    val primaryTitle: String
        get() = when {
            matchedEntries.isNotEmpty() -> matchedEntries.joinToString(" • ") { it.title }
            weeklyOffDay != null -> "Libur Pekan (${weeklyOffDay.label})"
            else -> "Hari Libur"
        }

    val detailLine: String
        get() {
            val parts = mutableListOf<String>()
            matchedEntries.forEach { entry ->
                val notePart = entry.notes.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                parts.add("${entry.category.shortLabel}: ${entry.title}$notePart")
            }
            if (weeklyOffDay != null) {
                parts.add("Libur Pekan (${weeklyOffDay.label})")
            }
            return parts.joinToString(" • ")
        }

    val suggestedJournalTitle: String?
        get() = matchedEntries.firstOrNull()?.title?.takeIf { it.isNotBlank() }
}

data class HolidayConfig(
    val weeklyOffDays: List<Int> = listOf(ScheduleDay.MINGGU.isoDay),
    val entries: List<HolidayEntry> = emptyList(),
    val isSaved: Boolean = false
) {
    val sortedWeeklyOffDays: List<Int>
        get() = weeklyOffDays.filter { it in 1..7 }.distinct().sorted()

    val sortedEntries: List<HolidayEntry>
        get() = entries.sortedWith(compareBy<HolidayEntry> { it.safeStartDateKey }.thenBy { it.title.lowercase() })

    fun matchForDate(dateMillis: Long): HolidayMatch? {
        val dateKey = JournalPhotoCodec.toDateKey(dateMillis)
        val dayEnum = ScheduleDay.fromDateMillis(dateMillis)
        val matched = sortedEntries.filter { it.matchesDateKey(dateKey) }
        val weeklyOff = dayEnum.takeIf { it.isoDay in sortedWeeklyOffDays }
        if (matched.isEmpty() && weeklyOff == null) return null
        return HolidayMatch(
            dateKey = dateKey,
            matchedEntries = matched,
            weeklyOffDay = weeklyOff
        )
    }

    fun toEntriesStorageList(): List<String> =
        sortedEntries
            .filter { it.title.isNotBlank() && it.safeStartDateKey.length == 10 }
            .take(MAX_HOLIDAY_ENTRIES)
            .map { it.toStorageString() }

    companion object {
        const val MAX_HOLIDAY_ENTRIES = 100

        fun defaultConfig(): HolidayConfig = HolidayConfig(
            weeklyOffDays = listOf(ScheduleDay.MINGGU.isoDay),
            entries = emptyList(),
            isSaved = false
        )

        fun fromDoc(doc: HolidaySettingsDoc?): HolidayConfig {
            if (doc == null) return defaultConfig()
            val weekly = doc.weeklyOffDays.filter { it in 1..7 }.distinct().sorted()
            val parsedEntries = doc.entries
                .mapNotNull { HolidayEntry.fromStorageString(it) }
                .take(MAX_HOLIDAY_ENTRIES)
            return HolidayConfig(
                weeklyOffDays = weekly,
                entries = parsedEntries,
                isSaved = true
            )
        }
    }
}

enum class AlarmCategory(
    val label: String,
    val defaultTitle: String,
    val defaultHour: Int,
    val defaultMinute: Int,
    val defaultNotes: String
) {
    BERANGKAT(
        label = "Berangkat Sekolah",
        defaultTitle = "Berangkat Sekolah / Madrasah",
        defaultHour = 6,
        defaultMinute = 0,
        defaultNotes = "Siapkan perlengkapan mengajar & berangkat tepat waktu"
    ),
    ABSEN_MASUK(
        label = "Absen Masuk Pusaka",
        defaultTitle = "Absensi Masuk Pusaka",
        defaultHour = 6,
        defaultMinute = 45,
        defaultNotes = "Lakukan presensi masuk di aplikasi Pusaka sebelum batas waktu"
    ),
    ABSEN_PULANG(
        label = "Absen Pulang Pusaka",
        defaultTitle = "Absensi Pulang Pusaka",
        defaultHour = 14,
        defaultMinute = 30,
        defaultNotes = "Jangan lupa presensi pulang di aplikasi Pusaka"
    ),
    LAINNYA(
        label = "Alarm Lainnya",
        defaultTitle = "Pengingat Kegiatan Sekolah",
        defaultHour = 7,
        defaultMinute = 0,
        defaultNotes = ""
    );

    companion object {
        fun fromRaw(raw: String): AlarmCategory =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: LAINNYA
    }
}

@Keep
@IgnoreExtraProperties
data class TeacherAlarm(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = AlarmCategory.LAINNYA.name,
    val hour: Int = 6,
    val minute: Int = 30,
    val activeDays: List<Int> = listOf(1, 2, 3, 4, 5, 6),
    val enabled: Boolean = true,
    val snoozeMinutes: Int = 10,
    val soundUri: String = "",
    val soundTitle: String = "Default Alarm HP",
    val skipHolidays: Boolean = true,
    val vibrate: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: AlarmCategory
        get() = AlarmCategory.fromRaw(category)

    val formattedTime: String
        get() = String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    val sortedActiveDays: List<Int>
        get() = activeDays.filter { it in 1..7 }.distinct().sorted()

    val formattedDaysSummary: String
        get() {
            val days = sortedActiveDays
            return when {
                days.isEmpty() -> "Sekali saja"
                days == listOf(1, 2, 3, 4, 5, 6, 7) -> "Setiap hari"
                days == listOf(1, 2, 3, 4, 5, 6) -> "Sen – Sab"
                days == listOf(1, 2, 3, 4, 5) -> "Sen – Jum"
                else -> days.joinToString(", ") { ScheduleDay.fromIsoDay(it).shortLabel }
            }
        }

    val safeSnoozeMinutes: Int
        get() = snoozeMinutes.coerceIn(1, 60)

    val displaySoundTitle: String
        get() = soundTitle.trim().ifBlank { "Default Alarm HP" }
}

data class PeriodTimeSlot(
    val periodNumber: Int,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int
) {
    val formattedStart: String
        get() = String.format(Locale.US, "%02d:%02d", startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))

    val formattedEnd: String
        get() = String.format(Locale.US, "%02d:%02d", endHour.coerceIn(0, 23), endMinute.coerceIn(0, 59))

    val formattedRange: String get() = "$formattedStart – $formattedEnd"

    val rawDurationMinutes: Int
        get() = (endHour * 60 + endMinute) - (startHour * 60 + startMinute)

    val isTimeRangeValid: Boolean get() = rawDurationMinutes > 0

    val formattedDuration: String
        get() = BellScheduleConfig.formatDuration(rawDurationMinutes)

    fun toStorageString(): String =
        "${periodNumber.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)}|$formattedStart|$formattedEnd"

    companion object {
        fun fromStorageString(raw: String): PeriodTimeSlot? {
            val parts = raw.split("|")
            if (parts.size < 3) return null
            val num = parts[0].trim().toIntOrNull()?.takeIf { it in 0..BellScheduleConfig.MAX_ALLOWED_PERIODS }
                ?: return null
            val start = parseHourMinute(parts[1]) ?: return null
            val end = parseHourMinute(parts[2]) ?: return null
            return PeriodTimeSlot(num, start.first, start.second, end.first, end.second)
        }

        internal fun parseHourMinute(raw: String): Pair<Int, Int>? {
            val hm = raw.trim().split(":")
            if (hm.size != 2) return null
            val h = hm[0].toIntOrNull()?.takeIf { it in 0..23 } ?: return null
            val m = hm[1].toIntOrNull()?.takeIf { it in 0..59 } ?: return null
            return h to m
        }
    }
}

data class BreakTimeSlot(
    val label: String,
    val afterPeriod: Int,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int
) {
    val formattedStart: String
        get() = String.format(Locale.US, "%02d:%02d", startHour.coerceIn(0, 23), startMinute.coerceIn(0, 59))

    val formattedEnd: String
        get() = String.format(Locale.US, "%02d:%02d", endHour.coerceIn(0, 23), endMinute.coerceIn(0, 59))

    val formattedRange: String get() = "$formattedStart – $formattedEnd"

    val rawDurationMinutes: Int
        get() = (endHour * 60 + endMinute) - (startHour * 60 + startMinute)

    val isTimeRangeValid: Boolean get() = rawDurationMinutes > 0

    val durationMinutes: Int
        get() = rawDurationMinutes.coerceAtLeast(5)

    val formattedDuration: String
        get() = BellScheduleConfig.formatDuration(rawDurationMinutes)

    fun toStorageString(): String {
        val cleanLabel = label.replace("|", " ").replace(";", " ").replace(",", " ")
            .trim().ifBlank { "Istirahat" }.take(30)
        return "$cleanLabel|${afterPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)}|$formattedStart|$formattedEnd"
    }

    companion object {
        fun fromStorageString(raw: String): BreakTimeSlot? {
            val parts = raw.split("|")
            if (parts.size < 4) return null
            val label = parts[0].trim().ifBlank { "Istirahat" }.take(30)
            val after = parts[1].trim().toIntOrNull()?.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)
                ?: return null
            val start = PeriodTimeSlot.parseHourMinute(parts[2]) ?: return null
            val end = PeriodTimeSlot.parseHourMinute(parts[3]) ?: return null
            return BreakTimeSlot(label, after, start.first, start.second, end.first, end.second)
        }
    }
}

data class DayBellSchedule(
    val maxPeriods: Int = 10,
    val includePeriodZero: Boolean = true,
    val periods: List<PeriodTimeSlot> = BellScheduleConfig.defaultPeriods(),
    val breaks: List<BreakTimeSlot> = BellScheduleConfig.defaultBreaks()
) {
    val safeMaxPeriods: Int get() = maxPeriods.coerceIn(1, BellScheduleConfig.MAX_ALLOWED_PERIODS)

    val availablePeriodNumbers: List<Int>
        get() = (if (includePeriodZero) listOf(0) else emptyList()) + (1..safeMaxPeriods).toList()

    val activePeriods: List<PeriodTimeSlot>
        get() {
            val byNum = periods.associateBy { it.periodNumber }
            val defaults = BellScheduleConfig.defaultPeriods().associateBy { it.periodNumber }
            return availablePeriodNumbers.map { num ->
                byNum[num] ?: defaults[num] ?: PeriodTimeSlot(num, 7, 0, 7, 45)
            }
        }

    val activeBreaks: List<BreakTimeSlot>
        get() = breaks
            .take(BellScheduleConfig.MAX_BREAKS)
            .filter { it.afterPeriod in 0 until safeMaxPeriods }
            .sortedWith(compareBy<BreakTimeSlot> { it.afterPeriod }.thenBy { it.startHour * 60 + it.startMinute })

    fun periodSlot(periodNumber: Int): PeriodTimeSlot? =
        periods.firstOrNull { it.periodNumber == periodNumber }
            ?: BellScheduleConfig.defaultPeriods().firstOrNull { it.periodNumber == periodNumber }

    fun clockRangeForPeriods(startPeriod: Int, endPeriod: Int): String {
        val safeStart = startPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)
        val safeEnd = endPeriod.coerceIn(safeStart, BellScheduleConfig.MAX_ALLOWED_PERIODS)
        val startSlot = periodSlot(safeStart)
        val endSlot = periodSlot(safeEnd)
        if (startSlot == null || endSlot == null) return ""
        return "${startSlot.formattedStart} – ${endSlot.formattedEnd}"
    }

    fun totalDurationMinutesForRange(startPeriod: Int, endPeriod: Int): Int {
        val safeStart = startPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)
        val safeEnd = endPeriod.coerceIn(safeStart, BellScheduleConfig.MAX_ALLOWED_PERIODS)
        val startSlot = periodSlot(safeStart) ?: return 0
        val endSlot = periodSlot(safeEnd) ?: return 0
        return (endSlot.endHour * 60 + endSlot.endMinute) - (startSlot.startHour * 60 + startSlot.startMinute)
    }

    fun breaksInsideRange(startPeriod: Int, endPeriod: Int): List<BreakTimeSlot> {
        if (endPeriod <= startPeriod) return emptyList()
        return breaks.take(BellScheduleConfig.MAX_BREAKS)
            .filter { it.afterPeriod in startPeriod until endPeriod }
            .sortedBy { it.afterPeriod }
    }

    fun toPeriodStorageList(): List<String> =
        activePeriods.map { it.toStorageString() }

    fun toBreakStorageList(): List<String> =
        breaks
            .take(BellScheduleConfig.MAX_BREAKS)
            .sortedWith(compareBy<BreakTimeSlot> { it.afterPeriod }.thenBy { it.startHour * 60 + it.startMinute })
            .map { it.toStorageString() }

    fun toDayOverrideStorageString(dayOfWeek: Int): String {
        val safeDay = dayOfWeek.coerceIn(1, 7)
        val zeroFlag = if (includePeriodZero) 1 else 0
        val periodsCsv = toPeriodStorageList().joinToString(",")
        val breaksCsv = toBreakStorageList().joinToString(",")
        return "$safeDay;$safeMaxPeriods;$zeroFlag;$periodsCsv;$breaksCsv".take(1000)
    }

    companion object {
        fun fromDayOverrideStorageString(raw: String): Pair<Int, DayBellSchedule>? {
            val parts = raw.split(";")
            if (parts.size < 4) return null
            val day = parts[0].trim().toIntOrNull()?.takeIf { it in 1..7 } ?: return null
            val maxP = parts[1].trim().toIntOrNull()?.coerceIn(1, BellScheduleConfig.MAX_ALLOWED_PERIODS)
                ?: return null
            val includeZero = parts[2].trim() == "1"
            val parsedPeriods = parts[3]
                .split(",")
                .filter { it.isNotBlank() }
                .mapNotNull { PeriodTimeSlot.fromStorageString(it) }
            val merged = BellScheduleConfig.defaultPeriods().associateBy { it.periodNumber }.toMutableMap()
            parsedPeriods.forEach { merged[it.periodNumber] = it }
            val finalPeriods = (0..BellScheduleConfig.MAX_ALLOWED_PERIODS).map { num ->
                merged[num] ?: if (num == 0) BellScheduleConfig.defaultPeriodZero()
                else PeriodTimeSlot(num, 7, 0, 7, 45)
            }
            val parsedBreaks = parts.getOrNull(4).orEmpty()
                .split(",")
                .filter { it.isNotBlank() }
                .mapNotNull { BreakTimeSlot.fromStorageString(it) }
                .take(BellScheduleConfig.MAX_BREAKS)
            return day to DayBellSchedule(
                maxPeriods = maxP,
                includePeriodZero = includeZero || parsedPeriods.any { it.periodNumber == 0 },
                periods = finalPeriods,
                breaks = parsedBreaks
            )
        }

        /** Preset Senin: Jam ke-0 Apel/Upacara 07:00-07:45, Jam ke-1 mulai 07:45 (45 mnt/jam). */
        fun mondayApelPreset(): DayBellSchedule {
            val apelZero = PeriodTimeSlot(0, 7, 0, 7, 45)
            val baseBreaks = listOf(
                BreakTimeSlot("Istirahat 1", afterPeriod = 3, startHour = 10, startMinute = 0, endHour = 10, endMinute = 15),
                BreakTimeSlot("Istirahat 2", afterPeriod = 6, startHour = 12, startMinute = 30, endHour = 13, endMinute = 0)
            )
            val (genPeriods, genBreaks) = BellScheduleConfig.generateAutoPeriods(
                firstStartHour = 7,
                firstStartMinute = 45,
                durationMinutes = 45,
                totalPeriods = BellScheduleConfig.MAX_ALLOWED_PERIODS,
                breaks = baseBreaks,
                periodZero = apelZero
            )
            return DayBellSchedule(
                maxPeriods = 10,
                includePeriodZero = true,
                periods = listOf(apelZero) + genPeriods,
                breaks = genBreaks
            )
        }

        /** Preset Jumat: Maks Jam ke-9, durasi 40 mnt/jam, Istirahat 2 Sholat Jumat 90 menit (11:15-12:45). */
        fun fridaySholatJumatPreset(): DayBellSchedule {
            val zeroSlot = BellScheduleConfig.defaultPeriodZero()
            val baseBreaks = listOf(
                BreakTimeSlot("Istirahat 1", afterPeriod = 3, startHour = 9, startMinute = 0, endHour = 9, endMinute = 15),
                BreakTimeSlot("Istirahat 2 Sholat Jumat", afterPeriod = 6, startHour = 11, startMinute = 15, endHour = 12, endMinute = 45)
            )
            val (genPeriods, genBreaks) = BellScheduleConfig.generateAutoPeriods(
                firstStartHour = 7,
                firstStartMinute = 0,
                durationMinutes = 40,
                totalPeriods = BellScheduleConfig.MAX_ALLOWED_PERIODS,
                breaks = baseBreaks
            )
            return DayBellSchedule(
                maxPeriods = 9,
                includePeriodZero = false,
                periods = listOf(zeroSlot) + genPeriods,
                breaks = genBreaks
            )
        }
    }
}

data class BellScheduleConfig(
    val maxPeriods: Int = 10,
    val includePeriodZero: Boolean = true,
    val periods: List<PeriodTimeSlot> = defaultPeriods(),
    val breaks: List<BreakTimeSlot> = defaultBreaks(),
    val dayOverrides: Map<Int, DayBellSchedule> = emptyMap(),
    val isCustomized: Boolean = false
) {
    val defaultDaySchedule: DayBellSchedule
        get() = DayBellSchedule(
            maxPeriods = maxPeriods,
            includePeriodZero = includePeriodZero,
            periods = periods,
            breaks = breaks
        )

    fun forDay(dayOfWeek: Int?): DayBellSchedule =
        if (dayOfWeek != null && dayOfWeek in dayOverrides) {
            dayOverrides[dayOfWeek] ?: defaultDaySchedule
        } else {
            defaultDaySchedule
        }

    fun hasCustomDay(dayOfWeek: Int): Boolean = dayOfWeek in dayOverrides

    fun customDayNumbers(): List<Int> = dayOverrides.keys.filter { it in 1..7 }.sorted()

    val safeMaxPeriods: Int get() = defaultDaySchedule.safeMaxPeriods

    val availablePeriodNumbers: List<Int> get() = defaultDaySchedule.availablePeriodNumbers

    val activePeriods: List<PeriodTimeSlot> get() = defaultDaySchedule.activePeriods

    val activeBreaks: List<BreakTimeSlot> get() = defaultDaySchedule.activeBreaks

    fun periodSlot(periodNumber: Int): PeriodTimeSlot? = defaultDaySchedule.periodSlot(periodNumber)

    fun clockRangeForPeriods(startPeriod: Int, endPeriod: Int): String =
        defaultDaySchedule.clockRangeForPeriods(startPeriod, endPeriod)

    fun totalDurationMinutesForRange(startPeriod: Int, endPeriod: Int): Int =
        defaultDaySchedule.totalDurationMinutesForRange(startPeriod, endPeriod)

    fun breaksInsideRange(startPeriod: Int, endPeriod: Int): List<BreakTimeSlot> =
        defaultDaySchedule.breaksInsideRange(startPeriod, endPeriod)

    fun toPeriodStorageList(): List<String> = defaultDaySchedule.toPeriodStorageList()

    fun toBreakStorageList(): List<String> = defaultDaySchedule.toBreakStorageList()

    fun toDayOverridesStorageList(): List<String> =
        dayOverrides.entries
            .filter { it.key in 1..7 }
            .sortedBy { it.key }
            .take(7)
            .map { (day, cfg) -> cfg.toDayOverrideStorageString(day) }

    companion object {
        const val MAX_ALLOWED_PERIODS = 11
        const val MAX_BREAKS = 2

        fun formatDuration(minutes: Int): String {
            if (minutes <= 0) return "Waktu tidak valid"
            val hours = minutes / 60
            val rem = minutes % 60
            return when {
                hours == 0 -> "$minutes menit"
                rem == 0 -> "$hours jam ($minutes menit)"
                else -> "$hours jam $rem menit"
            }
        }

        fun defaultPeriodZero(): PeriodTimeSlot =
            PeriodTimeSlot(periodNumber = 0, startHour = 6, startMinute = 45, endHour = 7, endMinute = 0)

        fun defaultBreaks(): List<BreakTimeSlot> = listOf(
            BreakTimeSlot("Istirahat 1", afterPeriod = 3, startHour = 9, startMinute = 15, endHour = 9, endMinute = 30),
            BreakTimeSlot("Istirahat 2", afterPeriod = 6, startHour = 11, startMinute = 45, endHour = 12, endMinute = 15)
        )

        fun defaultPeriods(): List<PeriodTimeSlot> =
            listOf(defaultPeriodZero()) + generateAutoPeriods(
                firstStartHour = 7,
                firstStartMinute = 0,
                durationMinutes = 45,
                totalPeriods = MAX_ALLOWED_PERIODS,
                breaks = defaultBreaks()
            ).first

        fun defaultConfig(): BellScheduleConfig = BellScheduleConfig(
            maxPeriods = 10,
            includePeriodZero = true,
            periods = defaultPeriods(),
            breaks = defaultBreaks(),
            dayOverrides = emptyMap(),
            isCustomized = false
        )

        /**
         * Auto-generates consecutive period times (Jam ke-1..totalPeriods) starting at
         * [firstStartHour]:[firstStartMinute] with [durationMinutes] per lesson period,
         * inserting each active break right after its configured [BreakTimeSlot.afterPeriod]
         * while preserving the exact input order/identity of [breaks] (Istirahat 1 & Istirahat 2).
         * Supports break durations up to 180 minutes (e.g., Sholat Jumat).
         */
        fun generateAutoPeriods(
            firstStartHour: Int,
            firstStartMinute: Int,
            durationMinutes: Int,
            totalPeriods: Int = MAX_ALLOWED_PERIODS,
            breaks: List<BreakTimeSlot>,
            periodZero: PeriodTimeSlot? = null
        ): Pair<List<PeriodTimeSlot>, List<BreakTimeSlot>> {
            val safeDuration = durationMinutes.coerceIn(15, 90)
            val safeTotal = totalPeriods.coerceIn(1, MAX_ALLOWED_PERIODS)
            val generatedPeriods = mutableListOf<PeriodTimeSlot>()
            val limitedBreaks = breaks.take(MAX_BREAKS)
            val updatedBreaks = limitedBreaks.toMutableList()
            val breakIndicesByAfter = limitedBreaks.indices.groupBy { limitedBreaks[it].afterPeriod }

            var cursor = firstStartHour.coerceIn(0, 22) * 60 + firstStartMinute.coerceIn(0, 59)

            // Handle any break placed right after Jam ke-0 before Jam ke-1 starts
            breakIndicesByAfter[0]?.forEach { idx ->
                val brk = limitedBreaks[idx]
                val bDuration = brk.durationMinutes.coerceIn(5, 180)
                val zeroEnd = periodZero?.let { it.endHour * 60 + it.endMinute }
                val bStart = (zeroEnd ?: cursor).coerceAtMost(23 * 60 + 45)
                val bEnd = (bStart + bDuration).coerceAtMost(23 * 60 + 59)
                updatedBreaks[idx] = brk.copy(
                    startHour = bStart / 60,
                    startMinute = bStart % 60,
                    endHour = bEnd / 60,
                    endMinute = bEnd % 60
                )
                if (bEnd > cursor) {
                    cursor = bEnd
                }
            }

            for (periodNum in 1..safeTotal) {
                val startTotal = cursor.coerceAtMost(23 * 60 + 40)
                val endTotal = (startTotal + safeDuration).coerceAtMost(23 * 60 + 59)
                generatedPeriods.add(
                    PeriodTimeSlot(
                        periodNumber = periodNum,
                        startHour = startTotal / 60,
                        startMinute = startTotal % 60,
                        endHour = endTotal / 60,
                        endMinute = endTotal % 60
                    )
                )
                cursor = endTotal

                breakIndicesByAfter[periodNum]?.forEach { idx ->
                    val brk = limitedBreaks[idx]
                    val bDuration = brk.durationMinutes.coerceIn(5, 180)
                    val bStart = cursor.coerceAtMost(23 * 60 + 45)
                    val bEnd = (bStart + bDuration).coerceAtMost(23 * 60 + 59)
                    updatedBreaks[idx] = brk.copy(
                        startHour = bStart / 60,
                        startMinute = bStart % 60,
                        endHour = bEnd / 60,
                        endMinute = bEnd % 60
                    )
                    cursor = bEnd
                }
            }
            return generatedPeriods to updatedBreaks
        }

        fun fromDoc(doc: BellScheduleSettingsDoc?): BellScheduleConfig {
            if (doc == null) return defaultConfig()
            val maxP = doc.maxPeriods.coerceIn(1, MAX_ALLOWED_PERIODS)
            val parsedPeriods = doc.periodSlots.mapNotNull { PeriodTimeSlot.fromStorageString(it) }
            val hasZero = parsedPeriods.any { it.periodNumber == 0 }
            val mergedPeriods = defaultPeriods().associateBy { it.periodNumber }.toMutableMap()
            parsedPeriods.forEach { mergedPeriods[it.periodNumber] = it }
            val finalPeriods = (0..MAX_ALLOWED_PERIODS).map { num ->
                mergedPeriods[num] ?: if (num == 0) defaultPeriodZero() else PeriodTimeSlot(num, 7, 0, 7, 45)
            }
            val parsedBreaks = doc.breakSlots.mapNotNull { BreakTimeSlot.fromStorageString(it) }.take(MAX_BREAKS)
            val parsedOverrides = doc.dayOverrides
                .mapNotNull { DayBellSchedule.fromDayOverrideStorageString(it) }
                .toMap()
            return BellScheduleConfig(
                maxPeriods = maxP,
                includePeriodZero = hasZero,
                periods = finalPeriods,
                breaks = parsedBreaks,
                dayOverrides = parsedOverrides,
                isCustomized = true
            )
        }

        fun formatPeriodRangeLabel(startPeriod: Int, endPeriod: Int): String {
            val s = startPeriod.coerceIn(0, MAX_ALLOWED_PERIODS)
            val e = endPeriod.coerceIn(s, MAX_ALLOWED_PERIODS)
            return if (s == e) "$s" else "$s–$e"
        }

        fun parsePeriodRange(lessonHour: String, startPeriod: Int, endPeriod: Int): Pair<Int, Int> {
            if (startPeriod in 0..MAX_ALLOWED_PERIODS) {
                val safeEnd = if (endPeriod in startPeriod..MAX_ALLOWED_PERIODS) endPeriod else startPeriod
                return startPeriod to safeEnd
            }
            val nums = Regex("\\d+").findAll(lessonHour)
                .mapNotNull { it.value.toIntOrNull() }
                .filter { it in 0..MAX_ALLOWED_PERIODS }
                .toList()
            return when {
                nums.isEmpty() -> 1 to 2
                nums.size == 1 -> nums[0] to nums[0]
                else -> {
                    val s = nums.first()
                    val e = nums.last().coerceAtLeast(s)
                    s to e
                }
            }
        }
    }
}

data class JournalPrefillDraft(
    val dateMillis: Long,
    val className: String,
    val lessonHour: String,
    val materialHint: String = ""
)

data class CategoryWeights(
    val tugasPercent: Int = 20,
    val uhPercent: Int = 30,
    val utsPercent: Int = 25,
    val uasPercent: Int = 25,
    val lainnyaPercent: Int = 0,
    val kkmThreshold: Double = 75.0
)

data class StudentRecap(
    val student: Student,
    val tugasAvg: Double?,
    val uhAvg: Double?,
    val utsAvg: Double?,
    val uasAvg: Double?,
    val lainnyaAvg: Double?,
    val finalScore: Double?,
    val gradedCount: Int,
    val totalAssessments: Int,
    val predicate: String,
    val passedKkm: Boolean
)

data class ParsedStudentRow(
    val name: String,
    val nis: String,
    val className: String
)

data class ParsedGradeRow(
    val student: Student,
    val rawInput: String,
    val normalizedRawValue: String,
    val normalizedScore: Double,
    val matchReason: String
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
