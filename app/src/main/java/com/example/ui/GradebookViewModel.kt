package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlarmCategory
import com.example.data.Assessment
import com.example.data.AssessmentCategory
import com.example.data.AttendanceRecord
import com.example.data.AttendanceStatus
import com.example.data.BellScheduleConfig
import com.example.data.CategoryWeights
import com.example.data.GeneralSettings
import com.example.data.GradeRecord
import com.example.data.GradebookRepository
import com.example.data.HolidayConfig
import com.example.data.JournalAttendanceSummary
import com.example.data.JournalPhotoCodec
import com.example.data.ParsedBackupPayload
import com.example.data.ParsedGradeRow
import com.example.data.ParsedStudentRow
import com.example.data.RestoreMode
import com.example.data.RestoreStats
import com.example.data.ScaleType
import com.example.data.ScheduleDay
import com.example.data.ScoreConverter
import com.example.data.Student
import com.example.data.StudentRecap
import com.example.data.TeacherAlarm
import com.example.data.TeacherJournal
import com.example.data.TeachingSchedule
import com.example.data.UiState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GradebookSnapshot(
    val students: List<Student> = emptyList(),
    val assessments: List<Assessment> = emptyList(),
    val grades: List<GradeRecord> = emptyList(),
    val journals: List<TeacherJournal> = emptyList(),
    val attendance: List<AttendanceRecord> = emptyList(),
    val schedules: List<TeachingSchedule> = emptyList(),
    val bellSchedule: BellScheduleConfig = BellScheduleConfig.defaultConfig(),
    val generalSettings: GeneralSettings = GeneralSettings(),
    val holidayConfig: HolidayConfig = HolidayConfig.defaultConfig(),
    val alarms: List<TeacherAlarm> = emptyList()
) {
    val gradesByKey: Map<String, GradeRecord> =
        grades.associateBy { GradebookRepository.gradeDocumentId(it.assessmentId, it.studentId) }

    val attendanceByKey: Map<String, AttendanceRecord> =
        attendance.associateBy { GradebookRepository.attendanceDocumentId(it.dateKey, it.studentId) }

    val availableClasses: List<String> =
        students.map { it.className }.filter { it.isNotBlank() }.distinct().sorted()

    val allKnownClasses: List<String> =
        (students.map { it.className } +
            journals.map { it.className } +
            attendance.map { it.className } +
            schedules.map { it.className } +
            generalSettings.allAssignedClasses)
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()

    fun attendanceSummaryFor(dateMillis: Long, className: String): JournalAttendanceSummary {
        val dateKey = JournalPhotoCodec.toDateKey(dateMillis)
        val matchedRecords = attendance.filter {
            it.dateKey == dateKey && it.className.equals(className, ignoreCase = true)
        }
        val classStudentCount = students.count { it.className.equals(className, ignoreCase = true) }
        return JournalAttendanceSummary(
            dateKey = dateKey,
            className = className,
            totalStudents = maxOf(classStudentCount, matchedRecords.size),
            recordedCount = matchedRecords.size,
            hadirCount = matchedRecords.count { it.statusEnum == AttendanceStatus.HADIR },
            alphaCount = matchedRecords.count { it.statusEnum == AttendanceStatus.ALPHA },
            izinCount = matchedRecords.count { it.statusEnum == AttendanceStatus.IZIN },
            sakitCount = matchedRecords.count { it.statusEnum == AttendanceStatus.SAKIT },
            terlambatCount = matchedRecords.count { it.statusEnum == AttendanceStatus.TERLAMBAT },
            records = matchedRecords
        )
    }

    private fun normalizeLessonHour(raw: String): String =
        raw.trim().lowercase().replace(Regex("[\\s–—-]+"), "-")

    fun schedulesForDay(day: ScheduleDay): List<TeachingSchedule> =
        schedules
            .filter { it.dayEnum == day }
            .sortedWith(compareBy<TeachingSchedule> { it.resolvedStartPeriod }.thenBy { it.className.lowercase() })

    fun schedulesForDate(dateMillis: Long): List<TeachingSchedule> =
        schedulesForDay(ScheduleDay.fromDateMillis(dateMillis))

    fun scheduledClassesForDate(dateMillis: Long): List<String> =
        schedulesForDate(dateMillis)
            .map { it.className.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    fun schedulesForDateAndClass(dateMillis: Long, className: String): List<TeachingSchedule> {
        val target = className.trim()
        if (target.isEmpty()) return emptyList()
        return schedulesForDate(dateMillis).filter { it.className.equals(target, ignoreCase = true) }
    }

    fun schedulesForToday(nowMillis: Long = System.currentTimeMillis()): List<TeachingSchedule> =
        schedulesForDay(ScheduleDay.fromDateMillis(nowMillis))

    fun hasConfiguredAssignedClasses(): Boolean =
        generalSettings.allAssignedClasses.isNotEmpty()

    fun isClassTaughtByTeacher(className: String): Boolean {
        val clean = className.trim()
        if (clean.isEmpty()) return false
        val assigned = generalSettings.allAssignedClasses
        if (assigned.isNotEmpty()) {
            return assigned.any { it.equals(clean, ignoreCase = true) }
        }
        if (schedules.isNotEmpty()) {
            return schedules.any { it.className.equals(clean, ignoreCase = true) }
        }
        return true
    }

    fun isClassScheduledOnDate(className: String, dateMillis: Long): Boolean =
        schedulesForDateAndClass(dateMillis, className).isNotEmpty()

    fun untaughtClassWarningForSchedule(className: String): String? {
        val clean = className.trim()
        if (clean.isEmpty()) return null
        val assigned = generalSettings.allAssignedClasses
        if (assigned.isNotEmpty() && assigned.none { it.equals(clean, ignoreCase = true) }) {
            return "Kelas $clean tidak termasuk daftar kelas yang Anda ajar di Pengaturan Umum (${generalSettings.displayClassesSummary})."
        }
        return null
    }

    fun classWarningForDate(className: String, dateMillis: Long): String? {
        val clean = className.trim()
        if (clean.isEmpty()) return null
        val assigned = generalSettings.allAssignedClasses
        if (assigned.isNotEmpty() && assigned.none { it.equals(clean, ignoreCase = true) }) {
            return "Kelas $clean tidak termasuk kelas yang Anda ajar di Pengaturan Umum (${generalSettings.displayClassesSummary})."
        }
        if (schedules.isNotEmpty() && !isClassScheduledOnDate(clean, dateMillis)) {
            val dayLabel = ScheduleDay.fromDateMillis(dateMillis).label
            val scheduledToday = scheduledClassesForDate(dateMillis)
            return if (scheduledToday.isEmpty()) {
                "Tidak ada jadwal mengajar Anda pada hari $dayLabel. Kelas $clean tidak terjadwal di hari ini."
            } else {
                "Kelas $clean tidak ada di jadwal mengajar Anda hari $dayLabel (Jadwal $dayLabel: ${scheduledToday.joinToString(", ")})."
            }
        }
        return null
    }

    fun isJournalFilledForSchedule(
        schedule: TeachingSchedule,
        dateMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val dateKey = JournalPhotoCodec.toDateKey(dateMillis)
        val targetHour = normalizeLessonHour(schedule.lessonHour)
        return journals.any { j ->
            JournalPhotoCodec.toDateKey(j.dateMillis) == dateKey &&
                j.className.equals(schedule.className, ignoreCase = true) &&
                normalizeLessonHour(j.lessonHour) == targetHour
        }
    }

    fun pendingSchedulesToday(nowMillis: Long = System.currentTimeMillis()): List<TeachingSchedule> =
        schedulesForToday(nowMillis).filter { !isJournalFilledForSchedule(it, nowMillis) }
}

class GradebookViewModel(
    private val repository: GradebookRepository,
    private val currentUserId: String
) : ViewModel() {

    private var hasUserChosenClassFilter = false
    private val _selectedClassFilter = MutableStateFlow(ALL_CLASSES)
    val selectedClassFilter: StateFlow<String> = _selectedClassFilter.asStateFlow()

    private val _weights = MutableStateFlow(CategoryWeights())
    val weights: StateFlow<CategoryWeights> = _weights.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _lastCloudSyncMillis = MutableStateFlow(System.currentTimeMillis())
    val lastCloudSyncMillis: StateFlow<Long> = _lastCloudSyncMillis.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    val uiState: StateFlow<UiState<GradebookSnapshot>> = combine(
        combine(
            repository.observeStudents(currentUserId),
            repository.observeAssessments(currentUserId),
            repository.observeGrades(currentUserId)
        ) { students, assessments, grades -> Triple(students, assessments, grades) },
        combine(
            repository.observeJournals(currentUserId),
            repository.observeAttendance(currentUserId),
            repository.observeSchedules(currentUserId)
        ) { journals, attendance, schedules -> Triple(journals, attendance, schedules) },
        combine(
            repository.observeBellSchedule(currentUserId),
            repository.observeGeneralSettings(currentUserId),
            repository.observeHolidaySettings(currentUserId)
        ) { bellSchedule, generalSettings, holidayConfig ->
            Triple(bellSchedule, generalSettings, holidayConfig)
        },
        repository.observeAlarms(currentUserId)
    ) { (students, assessments, grades), (journals, attendance, schedules), (bellSchedule, generalSettings, holidayConfig), alarms ->
        UiState.Success(
            GradebookSnapshot(
                students = students,
                assessments = assessments,
                grades = grades,
                journals = journals,
                attendance = attendance,
                schedules = schedules,
                bellSchedule = bellSchedule,
                generalSettings = generalSettings,
                holidayConfig = holidayConfig,
                alarms = alarms
            )
        ) as UiState<GradebookSnapshot>
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing gradebook", rootError)
            emit(UiState.Error(rootError.message ?: "Gagal memuat data penilaian."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun setClassFilter(className: String) {
        hasUserChosenClassFilter = true
        _selectedClassFilter.value = className
    }

    fun ensureDefaultSingleClass(
        availableClasses: List<String>,
        preferredClasses: List<String> = emptyList()
    ) {
        if (availableClasses.isEmpty()) return
        val current = _selectedClassFilter.value
        val currentStillValid = current == ALL_CLASSES || availableClasses.any { it.equals(current, ignoreCase = true) }
        if (!currentStillValid) {
            _selectedClassFilter.value = pickPreferredDefaultClass(availableClasses, preferredClasses)
            return
        }
        if (!hasUserChosenClassFilter && current == ALL_CLASSES) {
            _selectedClassFilter.value = pickPreferredDefaultClass(availableClasses, preferredClasses)
        }
    }

    private fun pickPreferredDefaultClass(
        availableClasses: List<String>,
        preferredClasses: List<String>
    ): String {
        val preferredMatch = preferredClasses.firstNotNullOfOrNull { pref ->
            availableClasses.firstOrNull { it.equals(pref, ignoreCase = true) }
        }
        return preferredMatch ?: availableClasses.first()
    }

    fun updateWeights(newWeights: CategoryWeights) {
        _weights.value = newWeights
        _messages.tryEmit("Bobot nilai & KKM diperbarui")
    }

    fun suggestNextTitle(category: AssessmentCategory, assessments: List<Assessment>): String {
        val existingInCategory = assessments.filter { it.categoryEnum == category }
        return when (category) {
            AssessmentCategory.TUGAS -> "Tugas ${existingInCategory.size + 1}"
            AssessmentCategory.UH -> "UH ${existingInCategory.size + 1}"
            AssessmentCategory.UTS -> if (existingInCategory.isEmpty()) "UTS" else "UTS ${existingInCategory.size + 1}"
            AssessmentCategory.UAS -> if (existingInCategory.isEmpty()) "UAS" else "UAS ${existingInCategory.size + 1}"
            AssessmentCategory.LAINNYA -> "Penilaian ${existingInCategory.size + 1}"
        }
    }

    fun computeRecaps(
        snapshot: GradebookSnapshot,
        classFilter: String,
        weights: CategoryWeights
    ): List<StudentRecap> {
        val filteredStudents = if (classFilter == ALL_CLASSES) {
            snapshot.students
        } else {
            snapshot.students.filter { it.className.equals(classFilter, ignoreCase = true) }
        }

        return filteredStudents.map { student ->
            val applicableAssessments = snapshot.assessments.filter {
                it.className.isBlank() || it.className.equals(student.className, ignoreCase = true)
            }
            val studentGrades = applicableAssessments.mapNotNull { assessment ->
                val grade = snapshot.gradesByKey[GradebookRepository.gradeDocumentId(assessment.id, student.id)]
                if (grade != null) assessment to grade else null
            }

            fun categoryAvg(category: AssessmentCategory): Double? {
                val items = studentGrades.filter { it.first.categoryEnum == category }
                if (items.isEmpty()) return null
                val totalWeight = items.sumOf { it.first.weight.coerceAtLeast(0.01) }
                return items.sumOf { it.second.normalizedScore * it.first.weight.coerceAtLeast(0.01) } / totalWeight
            }

            val tugasAvg = categoryAvg(AssessmentCategory.TUGAS)
            val uhAvg = categoryAvg(AssessmentCategory.UH)
            val utsAvg = categoryAvg(AssessmentCategory.UTS)
            val uasAvg = categoryAvg(AssessmentCategory.UAS)
            val lainnyaAvg = categoryAvg(AssessmentCategory.LAINNYA)

            val weightedParts = listOfNotNull(
                tugasAvg?.let { it to weights.tugasPercent },
                uhAvg?.let { it to weights.uhPercent },
                utsAvg?.let { it to weights.utsPercent },
                uasAvg?.let { it to weights.uasPercent },
                lainnyaAvg?.let { it to weights.lainnyaPercent }
            )

            val finalScore = when {
                studentGrades.isEmpty() -> null
                weightedParts.sumOf { it.second } > 0 -> {
                    val activeWeightSum = weightedParts.sumOf { it.second }.toDouble()
                    weightedParts.sumOf { (score, pct) -> score * pct } / activeWeightSum
                }
                else -> studentGrades.map { it.second.normalizedScore }.average()
            }

            StudentRecap(
                student = student,
                tugasAvg = tugasAvg,
                uhAvg = uhAvg,
                utsAvg = utsAvg,
                uasAvg = uasAvg,
                lainnyaAvg = lainnyaAvg,
                finalScore = finalScore,
                gradedCount = studentGrades.size,
                totalAssessments = applicableAssessments.size,
                predicate = ScoreConverter.predicateForScore(finalScore),
                passedKkm = finalScore != null && finalScore >= weights.kkmThreshold
            )
        }
    }

    // --- STUDENT ACTIONS ---

    fun addStudent(name: String, nis: String, className: String, currentCount: Int) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addStudent(name, nis, className, currentCount.toLong())
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Siswa \"$name\" berhasil ditambahkan")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menambah siswa")
            }
        }
    }

    fun importStudents(rows: List<ParsedStudentRow>, currentCount: Int) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addStudentsBatch(rows, currentCount.toLong())
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count siswa berhasil diimpor")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal mengimpor siswa")
            }
        }
    }

    fun updateStudent(student: Student, name: String, nis: String, className: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateStudent(student.id, name, nis, className, student.orderIndex)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Data siswa diperbarui")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal memperbarui siswa")
            }
        }
    }

    fun deleteStudent(student: Student, snapshot: GradebookSnapshot) {
        viewModelScope.launch {
            _isBusy.value = true
            val relatedGradeIds = snapshot.grades
                .filter { it.studentId == student.id }
                .map { it.id }
            val result = repository.deleteStudent(student.id, relatedGradeIds)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Siswa \"${student.name}\" dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus siswa")
            }
        }
    }

    fun deleteStudentsBatch(studentIds: Set<String>, snapshot: GradebookSnapshot) {
        if (studentIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val relatedGradeIds = snapshot.grades
                .filter { it.studentId in studentIds }
                .map { it.id }
            val result = repository.deleteStudentsBatch(studentIds.toList(), relatedGradeIds)
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count siswa berhasil dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus siswa terpilih")
            }
        }
    }

    // --- ASSESSMENT ACTIONS ---

    fun addAssessment(
        title: String,
        description: String,
        category: AssessmentCategory,
        scaleType: ScaleType,
        criteriaLabels: List<String>,
        weight: Double,
        kkm: Double,
        className: String,
        currentCount: Int
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addAssessment(
                title = title,
                description = description,
                category = category,
                scaleType = scaleType,
                criteriaLabels = criteriaLabels,
                weight = weight,
                kkm = kkm,
                className = className,
                orderIndex = currentCount.toLong()
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Penilaian \"$title\" berhasil dibuat")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal membuat penilaian")
            }
        }
    }

    fun createStarterPack(currentCount: Int) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createStarterAssessmentPack(currentCount.toLong())
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count paket penilaian standar (Tugas, UH, UTS, UAS) dibuat")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal membuat paket standar")
            }
        }
    }

    fun updateAssessment(
        assessment: Assessment,
        title: String,
        description: String,
        category: AssessmentCategory,
        scaleType: ScaleType,
        criteriaLabels: List<String>,
        weight: Double,
        kkm: Double,
        className: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateAssessment(
                assessmentId = assessment.id,
                title = title,
                description = description,
                category = category,
                scaleType = scaleType,
                criteriaLabels = criteriaLabels,
                weight = weight,
                kkm = kkm,
                className = className,
                orderIndex = assessment.orderIndex
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Penilaian \"$title\" diperbarui")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal memperbarui penilaian")
            }
        }
    }

    fun deleteAssessment(assessment: Assessment, snapshot: GradebookSnapshot) {
        viewModelScope.launch {
            _isBusy.value = true
            val relatedGradeIds = snapshot.grades
                .filter { it.assessmentId == assessment.id }
                .map { it.id }
            val result = repository.deleteAssessment(assessment.id, relatedGradeIds)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Penilaian \"${assessment.title}\" dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus penilaian")
            }
        }
    }

    fun deleteAssessmentsBatch(assessmentIds: Set<String>, snapshot: GradebookSnapshot) {
        if (assessmentIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val relatedGradeIds = snapshot.grades
                .filter { it.assessmentId in assessmentIds }
                .map { it.id }
            val result = repository.deleteAssessmentsBatch(assessmentIds.toList(), relatedGradeIds)
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count penilaian berhasil dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus penilaian terpilih")
            }
        }
    }

    // --- GRADE ACTIONS ---

    fun saveGrade(
        assessmentId: String,
        studentId: String,
        rawValue: String,
        normalizedScore: Double,
        notes: String = "",
        existsInStore: Boolean
    ) {
        viewModelScope.launch {
            val result = repository.upsertGrade(
                assessmentId = assessmentId,
                studentId = studentId,
                rawValue = rawValue,
                normalizedScore = normalizedScore,
                notes = notes,
                existsInStore = existsInStore
            )
            result.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan nilai")
            }
        }
    }

    fun saveGradesBatch(
        assessmentId: String,
        rows: List<ParsedGradeRow>,
        existingGradeIds: Set<String>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val entries = rows.map { Triple(it.student.id, it.normalizedRawValue, it.normalizedScore) }
            val result = repository.upsertGradesBatch(assessmentId, entries, existingGradeIds)
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count nilai siswa berhasil disimpan")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan nilai massal")
            }
        }
    }

    fun markAllChecklist(
        assessmentId: String,
        students: List<Student>,
        yes: Boolean,
        existingGradeIds: Set<String>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val raw = if (yes) "YA" else "TIDAK"
            val score = if (yes) 100.0 else 0.0
            val entries = students.map { Triple(it.id, raw, score) }
            val result = repository.upsertGradesBatch(assessmentId, entries, existingGradeIds)
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count siswa ditandai ${if (yes) "Ya (100)" else "Tidak (0)"}")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menandai semua siswa")
            }
        }
    }

    fun deleteGrade(assessmentId: String, studentId: String) {
        viewModelScope.launch {
            val result = repository.deleteGrade(assessmentId, studentId)
            result.onSuccess {
                _messages.tryEmit("Nilai dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus nilai")
            }
        }
    }

    fun deleteGradesBatch(assessmentId: String, studentIds: Set<String>) {
        if (studentIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteGradesBatch(assessmentId, studentIds.toList())
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count nilai siswa berhasil dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus nilai terpilih")
            }
        }
    }

    // --- JOURNAL ACTIONS ---

    fun addJournal(
        dateMillis: Long,
        className: String,
        lessonHour: String,
        material: String,
        activity: String,
        activityPhotos: List<String>,
        notes: String,
        notesPhotos: List<String>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addJournal(
                dateMillis = dateMillis,
                className = className,
                lessonHour = lessonHour,
                material = material,
                activity = activity,
                activityPhotos = activityPhotos,
                notes = notes,
                notesPhotos = notesPhotos
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Jurnal guru berhasil disimpan")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan jurnal guru")
            }
        }
    }

    fun updateJournal(
        journal: TeacherJournal,
        dateMillis: Long,
        className: String,
        lessonHour: String,
        material: String,
        activity: String,
        activityPhotos: List<String>,
        notes: String,
        notesPhotos: List<String>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateJournal(
                journalId = journal.id,
                dateMillis = dateMillis,
                className = className,
                lessonHour = lessonHour,
                material = material,
                activity = activity,
                activityPhotos = activityPhotos,
                notes = notes,
                notesPhotos = notesPhotos
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Jurnal guru diperbarui")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal memperbarui jurnal guru")
            }
        }
    }

    fun deleteJournal(journal: TeacherJournal) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteJournal(journal.id)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Jurnal guru dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus jurnal")
            }
        }
    }

    fun deleteJournalsBatch(journalIds: Set<String>) {
        if (journalIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteJournalsBatch(journalIds.toList())
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count jurnal guru berhasil dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus jurnal terpilih")
            }
        }
    }

    // --- ATTENDANCE ACTIONS ---

    fun saveAttendance(
        dateMillis: Long,
        student: Student,
        status: AttendanceStatus,
        notes: String,
        existsInStore: Boolean
    ) {
        val dateKey = JournalPhotoCodec.toDateKey(dateMillis)
        viewModelScope.launch {
            val result = repository.upsertAttendance(
                dateKey = dateKey,
                dateMillis = dateMillis,
                student = student,
                status = status,
                notes = notes,
                existsInStore = existsInStore
            )
            result.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan absensi")
            }
        }
    }

    fun markAllAttendance(
        dateMillis: Long,
        students: List<Student>,
        status: AttendanceStatus,
        existingAttendanceIds: Set<String>
    ) {
        if (students.isEmpty()) return
        val dateKey = JournalPhotoCodec.toDateKey(dateMillis)
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.markAllAttendanceBatch(
                dateKey = dateKey,
                dateMillis = dateMillis,
                students = students,
                status = status,
                existingAttendanceIds = existingAttendanceIds
            )
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count siswa ditandai ${status.label}")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menandai absensi massal")
            }
        }
    }

    fun deleteAttendanceBatch(dateMillis: Long, studentIds: Set<String>) {
        if (studentIds.isEmpty()) return
        val dateKey = JournalPhotoCodec.toDateKey(dateMillis)
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteAttendanceBatch(dateKey, studentIds.toList())
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count data absensi berhasil dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus absensi terpilih")
            }
        }
    }

    // --- TEACHING SCHEDULE ACTIONS ---

    fun addSchedule(
        dayOfWeek: Int,
        className: String,
        startPeriod: Int,
        endPeriod: Int,
        subject: String,
        reminderHour: Int,
        reminderMinute: Int,
        reminderEnabled: Boolean,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addSchedule(
                dayOfWeek = dayOfWeek,
                className = className,
                startPeriod = startPeriod,
                endPeriod = endPeriod,
                subject = subject,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
                reminderEnabled = reminderEnabled,
                notes = notes
            )
            _isBusy.value = false
            result.onSuccess {
                val dayLabel = ScheduleDay.fromIsoDay(dayOfWeek).label
                val periodLabel = BellScheduleConfig.formatPeriodRangeLabel(startPeriod, endPeriod)
                _messages.tryEmit("Jadwal $dayLabel • $className (Jam ke-$periodLabel) disimpan")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan jadwal mengajar")
            }
        }
    }

    fun updateSchedule(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateSchedule(
                scheduleId = schedule.id,
                dayOfWeek = dayOfWeek,
                className = className,
                startPeriod = startPeriod,
                endPeriod = endPeriod,
                subject = subject,
                reminderHour = reminderHour,
                reminderMinute = reminderMinute,
                reminderEnabled = reminderEnabled,
                notes = notes
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Jadwal mengajar diperbarui")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal memperbarui jadwal")
            }
        }
    }

    fun saveBellSchedule(config: BellScheduleConfig) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveBellSchedule(config)
            _isBusy.value = false
            result.onSuccess {
                val customCount = config.customDayNumbers().size
                val suffix = if (customCount > 0) " + $customCount hari khusus" else ""
                _messages.tryEmit(
                    "Pengaturan jam pelajaran (${config.safeMaxPeriods} jam$suffix) disimpan"
                )
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan pengaturan jam pelajaran")
            }
        }
    }

    fun saveGeneralSettings(settings: GeneralSettings) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveGeneralSettings(settings)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Pengaturan umum madrasah & guru berhasil disimpan")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan pengaturan umum")
            }
        }
    }

    fun saveHolidayConfig(config: HolidayConfig, feedbackMessage: String = "Pengaturan hari libur berhasil disimpan") {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveHolidaySettings(config)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit(feedbackMessage)
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyimpan pengaturan hari libur")
            }
        }
    }

    fun toggleScheduleReminder(schedule: TeachingSchedule, enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleScheduleReminder(schedule.id, enabled)
            result.onSuccess {
                _messages.tryEmit(
                    if (enabled) "Pengingat ${schedule.className} (${schedule.formattedReminderTime}) diaktifkan"
                    else "Pengingat ${schedule.className} dinonaktifkan"
                )
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal mengubah status pengingat")
            }
        }
    }

    fun deleteSchedule(schedule: TeachingSchedule) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteSchedule(schedule.id)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Jadwal ${schedule.dayEnum.label} (${schedule.className}) dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus jadwal")
            }
        }
    }

    fun deleteSchedulesBatch(scheduleIds: Set<String>) {
        if (scheduleIds.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteSchedulesBatch(scheduleIds.toList())
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count jadwal mengajar berhasil dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus jadwal terpilih")
            }
        }
    }

    // --- TEACHER ALARMS ACTIONS ---

    fun addAlarm(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.addAlarm(
                title = title,
                category = category,
                hour = hour,
                minute = minute,
                activeDays = activeDays,
                enabled = enabled,
                snoozeMinutes = snoozeMinutes,
                soundUri = soundUri,
                soundTitle = soundTitle,
                skipHolidays = skipHolidays,
                vibrate = vibrate,
                notes = notes
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Alarm \"${title.trim()}\" berhasil ditambahkan")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menambahkan alarm")
            }
        }
    }

    fun updateAlarm(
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
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateAlarm(
                alarmId = alarm.id,
                title = title,
                category = category,
                hour = hour,
                minute = minute,
                activeDays = activeDays,
                enabled = enabled,
                snoozeMinutes = snoozeMinutes,
                soundUri = soundUri,
                soundTitle = soundTitle,
                skipHolidays = skipHolidays,
                vibrate = vibrate,
                notes = notes
            )
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Alarm \"${title.trim()}\" diperbarui")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal memperbarui alarm")
            }
        }
    }

    fun toggleAlarmEnabled(alarm: TeacherAlarm, enabled: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleAlarmEnabled(alarm.id, enabled)
            result.onSuccess {
                _messages.tryEmit(
                    if (enabled) "Alarm ${alarm.title} (${alarm.formattedTime}) diaktifkan"
                    else "Alarm ${alarm.title} dimatikan"
                )
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal mengubah status alarm")
            }
        }
    }

    fun deleteAlarm(alarm: TeacherAlarm) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteAlarm(alarm.id)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("Alarm \"${alarm.title}\" dihapus")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menghapus alarm")
            }
        }
    }

    fun createStarterAlarms() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.createStarterAlarms()
            _isBusy.value = false
            result.onSuccess { count ->
                _messages.tryEmit("$count alarm default (Berangkat & Pusaka) siap digunakan")
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal membuat paket alarm")
            }
        }
    }

    // --- BACKUP RESTORE & CLOUD SYNC ACTIONS ---

    fun forceSyncFromCloud(onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.forceSyncFromServer()
            _isBusy.value = false
            result.onSuccess { syncedAt ->
                _lastCloudSyncMillis.value = syncedAt
                _messages.tryEmit("Sinkronisasi cloud selesai — data terbaru dari akun Google Anda sudah dimuat.")
                onComplete(true)
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal menyinkronkan data dari server cloud.")
                onComplete(false)
            }
        }
    }

    fun restoreBackupPayload(
        payload: ParsedBackupPayload,
        mode: RestoreMode,
        onComplete: (Result<RestoreStats>) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.restoreBackup(payload, mode)
            _isBusy.value = false
            result.onSuccess { stats ->
                _lastCloudSyncMillis.value = System.currentTimeMillis()
                val modeText = if (mode == RestoreMode.REPLACE_ALL) "ditimpa & dipulihkan" else "digabungkan"
                _messages.tryEmit(
                    "Impor selesai: ${stats.totalRecords} data & ${stats.settingsRestored} pengaturan berhasil $modeText."
                )
            }.onFailure { err ->
                _messages.tryEmit(err.localizedMessage ?: "Gagal memulihkan data cadangan.")
            }
            onComplete(result)
        }
    }

    companion object {
        const val ALL_CLASSES = "Semua Kelas"
        private const val TAG = "GradebookVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
