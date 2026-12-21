package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GradebookRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "Pengguna harus masuk dengan Google terlebih dahulu." }
        return uid
    }

    private fun studentsCol(uid: String) =
        db.collection("users").document(uid).collection("students")

    private fun assessmentsCol(uid: String) =
        db.collection("users").document(uid).collection("assessments")

    private fun gradesCol(uid: String) =
        db.collection("users").document(uid).collection("grades")

    private fun journalsCol(uid: String) =
        db.collection("users").document(uid).collection("journals")

    private fun attendanceCol(uid: String) =
        db.collection("users").document(uid).collection("attendance")

    private fun schedulesCol(uid: String) =
        db.collection("users").document(uid).collection("schedules")

    private fun alarmsCol(uid: String) =
        db.collection("users").document(uid).collection("alarms")

    private fun bellScheduleDoc(uid: String) =
        db.collection("users").document(uid).collection("settings").document(BELL_SCHEDULE_DOC_ID)

    private fun generalSettingsDoc(uid: String) =
        db.collection("users").document(uid).collection("settings").document(GENERAL_SETTINGS_DOC_ID)

    private fun holidaySettingsDoc(uid: String) =
        db.collection("users").document(uid).collection("settings").document(HOLIDAY_SETTINGS_DOC_ID)

    fun observeStudents(userId: String): Flow<List<Student>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/students"
        emitAll(
            studentsCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Student::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<Student> { it.orderIndex }.thenBy { it.name.lowercase() })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeAssessments(userId: String): Flow<List<Assessment>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/assessments"
        emitAll(
            assessmentsCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Assessment::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<Assessment> { it.orderIndex }.thenBy { it.title.lowercase() })
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeGrades(userId: String): Flow<List<GradeRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/grades"
        emitAll(
            gradesCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GradeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeJournals(userId: String): Flow<List<TeacherJournal>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/journals"
        emitAll(
            journalsCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TeacherJournal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<TeacherJournal> { it.dateMillis }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeAttendance(userId: String): Flow<List<AttendanceRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/attendance"
        emitAll(
            attendanceCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AttendanceRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeSchedules(userId: String): Flow<List<TeachingSchedule>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/schedules"
        emitAll(
            schedulesCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TeachingSchedule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<TeachingSchedule> { it.dayOfWeek }
                            .thenBy { it.resolvedStartPeriod }
                            .thenBy { it.resolvedEndPeriod }
                            .thenBy { it.reminderHour }
                            .thenBy { it.reminderMinute }
                            .thenBy { it.className.lowercase() }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeBellSchedule(userId: String): Flow<BellScheduleConfig> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/settings/$BELL_SCHEDULE_DOC_ID"
        emitAll(
            bellScheduleDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        BellScheduleConfig.defaultConfig()
                    } else {
                        val doc = snapshot.toObject(
                            BellScheduleSettingsDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        BellScheduleConfig.fromDoc(doc)
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeGeneralSettings(userId: String): Flow<GeneralSettings> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/settings/$GENERAL_SETTINGS_DOC_ID"
        emitAll(
            generalSettingsDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        GeneralSettings()
                    } else {
                        val doc = snapshot.toObject(
                            GeneralSettingsDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        GeneralSettings.fromDoc(doc)
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeHolidaySettings(userId: String): Flow<HolidayConfig> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/settings/$HOLIDAY_SETTINGS_DOC_ID"
        emitAll(
            holidaySettingsDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        HolidayConfig.defaultConfig()
                    } else {
                        val doc = snapshot.toObject(
                            HolidaySettingsDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        HolidayConfig.fromDoc(doc)
                    }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    fun observeAlarms(userId: String): Flow<List<TeacherAlarm>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/alarms"
        emitAll(
            alarmsCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TeacherAlarm::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<TeacherAlarm> { it.hour }
                            .thenBy { it.minute }
                            .thenBy { it.title.lowercase() }
                    )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, userId, path)
                    throw error
                }
        )
    }

    private fun logStreamErrorIfActive(error: Throwable, userId: String, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
    }

    // --- STUDENT MUTATIONS ---

    suspend fun addStudent(
        name: String,
        nis: String,
        className: String,
        orderIndex: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Nama siswa tidak boleh kosong." }
            val cleanClass = className.trim().ifBlank { "Kelas A" }.take(50)
            val cleanNis = nis.trim().take(40)
            val safeOrder = orderIndex.coerceIn(0L, 100000L)

            val docRef = studentsCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "nis" to cleanNis,
                "className" to cleanClass,
                "orderIndex" to safeOrder,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addStudentsBatch(
        rows: List<ParsedStudentRow>,
        startOrderIndex: Long
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students"
        return try {
            val uid = requireUserId()
            val validRows = rows.mapNotNull { row ->
                val cleanName = row.name.trim().take(100)
                if (cleanName.isEmpty()) null
                else ParsedStudentRow(
                    name = cleanName,
                    nis = row.nis.trim().take(40),
                    className = row.className.trim().ifBlank { "Kelas A" }.take(50)
                )
            }
            require(validRows.isNotEmpty()) { "Tidak ada data siswa yang valid untuk diimpor." }
            docPath = "users/$uid/students"

            // Firestore WriteBatch limit is 500 ops; chunk cleanly at 400
            var orderCounter = startOrderIndex.coerceIn(0L, 99000L)
            validRows.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val docRef = studentsCol(uid).document()
                    val payload = mapOf(
                        "userId" to uid,
                        "name" to row.name,
                        "nis" to row.nis,
                        "className" to row.className,
                        "orderIndex" to (orderCounter++).coerceIn(0L, 100000L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(docRef, payload)
                }
                batch.commit().await()
            }
            Result.success(validRows.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStudent(
        studentId: String,
        name: String,
        nis: String,
        className: String,
        orderIndex: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students/$studentId"
        return try {
            val uid = requireUserId()
            require(studentId.isNotBlank()) { "ID siswa tidak valid." }
            val cleanName = name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Nama siswa tidak boleh kosong." }
            val cleanClass = className.trim().ifBlank { "Kelas A" }.take(50)
            val cleanNis = nis.trim().take(40)
            val safeOrder = orderIndex.coerceIn(0L, 100000L)

            val docRef = studentsCol(uid).document(studentId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "nis" to cleanNis,
                    "className" to cleanClass,
                    "orderIndex" to safeOrder,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStudent(studentId: String, relatedGradeIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students/$studentId"
        return try {
            val uid = requireUserId()
            require(studentId.isNotBlank()) { "ID siswa tidak valid." }
            val studentRef = studentsCol(uid).document(studentId)
            docPath = studentRef.path

            val allRefs = listOf(studentRef) + relatedGradeIds.filter { it.isNotBlank() }
                .map { gradesCol(uid).document(it) }
            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteStudentsBatch(
        studentIds: List<String>,
        relatedGradeIds: List<String>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/students"
        return try {
            val uid = requireUserId()
            val validStudentIds = studentIds.filter { it.isNotBlank() }.distinct()
            require(validStudentIds.isNotEmpty()) { "Tidak ada siswa yang dipilih untuk dihapus." }
            docPath = "users/$uid/students"

            val studentRefs = validStudentIds.map { studentsCol(uid).document(it) }
            val gradeRefs = relatedGradeIds.filter { it.isNotBlank() }.distinct()
                .map { gradesCol(uid).document(it) }
            val allRefs = studentRefs + gradeRefs

            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(validStudentIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- ASSESSMENT MUTATIONS ---

    suspend fun addAssessment(
        title: String,
        description: String,
        category: AssessmentCategory,
        scaleType: ScaleType,
        criteriaLabels: List<String>,
        weight: Double,
        kkm: Double,
        className: String,
        orderIndex: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/assessments"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Judul penilaian tidak boleh kosong." }
            val cleanDescription = description.trim().take(150)
            val safeCriteria = criteriaLabels.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(10)
            val docRef = assessmentsCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "description" to cleanDescription,
                "category" to category.name,
                "scaleType" to scaleType.name,
                "criteriaLabels" to safeCriteria,
                "weight" to weight.coerceIn(0.0, 100.0),
                "kkm" to kkm.coerceIn(0.0, 100.0),
                "className" to className.trim().take(50),
                "orderIndex" to orderIndex.coerceIn(0L, 100000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createStarterAssessmentPack(startOrderIndex: Long): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/assessments"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid/assessments"
            data class StarterItem(
                val title: String,
                val description: String,
                val category: AssessmentCategory,
                val scale: ScaleType
            )
            val starterItems = listOf(
                StarterItem("Tugas 1", "Hakikat Fisika", AssessmentCategory.TUGAS, ScaleType.SCALE_100),
                StarterItem("Tugas 2", "Pengukuran & Besaran", AssessmentCategory.TUGAS, ScaleType.CHECKLIST_YES_NO),
                StarterItem("UH 1", "Bab 1 Hakikat Fisika", AssessmentCategory.UH, ScaleType.SCALE_100),
                StarterItem("UH 2", "Bab 2 Pengukuran", AssessmentCategory.UH, ScaleType.SCALE_1_5),
                StarterItem("UH 3", "Bab 3 Gerak Lurus", AssessmentCategory.UH, ScaleType.SCALE_100),
                StarterItem("UTS", "Materi Bab 1 – 2", AssessmentCategory.UTS, ScaleType.SCALE_100),
                StarterItem("UAS", "Seluruh Materi Semester", AssessmentCategory.UAS, ScaleType.SCALE_100)
            )
            val batch = db.batch()
            starterItems.forEachIndexed { idx, item ->
                val docRef = assessmentsCol(uid).document()
                val payload = mapOf(
                    "userId" to uid,
                    "title" to item.title,
                    "description" to item.description,
                    "category" to item.category.name,
                    "scaleType" to item.scale.name,
                    "criteriaLabels" to emptyList<String>(),
                    "weight" to 1.0,
                    "kkm" to 75.0,
                    "className" to "",
                    "orderIndex" to (startOrderIndex + idx).coerceIn(0L, 100000L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(docRef, payload)
            }
            batch.commit().await()
            Result.success(starterItems.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAssessment(
        assessmentId: String,
        title: String,
        description: String,
        category: AssessmentCategory,
        scaleType: ScaleType,
        criteriaLabels: List<String>,
        weight: Double,
        kkm: Double,
        className: String,
        orderIndex: Long
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/assessments/$assessmentId"
        return try {
            val uid = requireUserId()
            require(assessmentId.isNotBlank()) { "ID penilaian tidak valid." }
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Judul penilaian tidak boleh kosong." }
            val cleanDescription = description.trim().take(150)
            val safeCriteria = criteriaLabels.map { it.trim().take(60) }.filter { it.isNotEmpty() }.take(10)

            val docRef = assessmentsCol(uid).document(assessmentId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "description" to cleanDescription,
                    "category" to category.name,
                    "scaleType" to scaleType.name,
                    "criteriaLabels" to safeCriteria,
                    "weight" to weight.coerceIn(0.0, 100.0),
                    "kkm" to kkm.coerceIn(0.0, 100.0),
                    "className" to className.trim().take(50),
                    "orderIndex" to orderIndex.coerceIn(0L, 100000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAssessment(assessmentId: String, relatedGradeIds: List<String>): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/assessments/$assessmentId"
        return try {
            val uid = requireUserId()
            require(assessmentId.isNotBlank()) { "ID penilaian tidak valid." }
            val assessmentRef = assessmentsCol(uid).document(assessmentId)
            docPath = assessmentRef.path

            val allRefs = listOf(assessmentRef) + relatedGradeIds.filter { it.isNotBlank() }
                .map { gradesCol(uid).document(it) }
            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAssessmentsBatch(
        assessmentIds: List<String>,
        relatedGradeIds: List<String>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/assessments"
        return try {
            val uid = requireUserId()
            val validAssessmentIds = assessmentIds.filter { it.isNotBlank() }.distinct()
            require(validAssessmentIds.isNotEmpty()) { "Tidak ada penilaian yang dipilih untuk dihapus." }
            docPath = "users/$uid/assessments"

            val assessmentRefs = validAssessmentIds.map { assessmentsCol(uid).document(it) }
            val gradeRefs = relatedGradeIds.filter { it.isNotBlank() }.distinct()
                .map { gradesCol(uid).document(it) }
            val allRefs = assessmentRefs + gradeRefs

            allRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(validAssessmentIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- GRADE MUTATIONS ---

    suspend fun upsertGrade(
        assessmentId: String,
        studentId: String,
        rawValue: String,
        normalizedScore: Double,
        notes: String,
        existsInStore: Boolean
    ): Result<Unit> {
        val gradeId = gradeDocumentId(assessmentId, studentId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/grades/$gradeId"
        return try {
            val uid = requireUserId()
            require(assessmentId.isNotBlank() && studentId.isNotBlank()) { "ID penilaian dan siswa wajib diisi." }
            val docRef = gradesCol(uid).document(gradeId)
            docPath = docRef.path

            val safeRaw = rawValue.trim().take(100)
            val safeScore = normalizedScore.coerceIn(0.0, 100.0)
            val safeNotes = notes.trim().take(200)

            if (existsInStore) {
                docRef.update(
                    mapOf(
                        "rawValue" to safeRaw,
                        "normalizedScore" to safeScore,
                        "notes" to safeNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "assessmentId" to assessmentId,
                        "studentId" to studentId,
                        "rawValue" to safeRaw,
                        "normalizedScore" to safeScore,
                        "notes" to safeNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsInStore) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertGradesBatch(
        assessmentId: String,
        entries: List<Triple<String, String, Double>>, // (studentId, rawValue, normalizedScore)
        existingGradeIds: Set<String>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/grades"
        return try {
            val uid = requireUserId()
            require(assessmentId.isNotBlank()) { "ID penilaian tidak valid." }
            require(entries.isNotEmpty()) { "Tidak ada nilai untuk disimpan." }
            docPath = "users/$uid/grades"

            entries.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (studentId, rawValue, score) ->
                    val gradeId = gradeDocumentId(assessmentId, studentId)
                    val docRef = gradesCol(uid).document(gradeId)
                    val safeRaw = rawValue.trim().take(100)
                    val safeScore = score.coerceIn(0.0, 100.0)
                    if (gradeId in existingGradeIds) {
                        batch.update(
                            docRef,
                            mapOf(
                                "rawValue" to safeRaw,
                                "normalizedScore" to safeScore,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "assessmentId" to assessmentId,
                                "studentId" to studentId,
                                "rawValue" to safeRaw,
                                "normalizedScore" to safeScore,
                                "notes" to "",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }
            Result.success(entries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGrade(assessmentId: String, studentId: String): Result<Unit> {
        val gradeId = gradeDocumentId(assessmentId, studentId)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/grades/$gradeId"
        return try {
            val uid = requireUserId()
            val docRef = gradesCol(uid).document(gradeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteGradesBatch(
        assessmentId: String,
        studentIds: List<String>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/grades"
        return try {
            val uid = requireUserId()
            require(assessmentId.isNotBlank()) { "ID penilaian tidak valid." }
            val validStudentIds = studentIds.filter { it.isNotBlank() }.distinct()
            require(validStudentIds.isNotEmpty()) { "Tidak ada nilai yang dipilih untuk dihapus." }
            docPath = "users/$uid/grades"

            val gradeRefs = validStudentIds.map { studentId ->
                gradesCol(uid).document(gradeDocumentId(assessmentId, studentId))
            }
            gradeRefs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
            }
            Result.success(validStudentIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- TEACHER JOURNAL MUTATIONS ---

    private fun sanitizePhotos(photos: List<String>): List<String> =
        photos.map { it.trim() }
            .filter { it.isNotEmpty() && it.length <= 150000 }
            .take(JournalPhotoCodec.MAX_PHOTOS_PER_SECTION)

    suspend fun addJournal(
        dateMillis: Long,
        className: String,
        lessonHour: String,
        material: String,
        activity: String,
        activityPhotos: List<String>,
        notes: String,
        notesPhotos: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journals"
        return try {
            val uid = requireUserId()
            val safeDate = dateMillis.coerceIn(1L, 4102444800000L)
            val cleanClass = className.trim().take(50)
            require(cleanClass.isNotEmpty()) { "Kelas wajib diisi." }
            val cleanHour = lessonHour.trim().take(30)
            require(cleanHour.isNotEmpty()) { "Jam ke- wajib diisi." }
            val cleanMaterial = material.trim().take(200)
            require(cleanMaterial.isNotEmpty()) { "Materi wajib diisi." }
            val cleanActivity = activity.trim().take(1500)
            val cleanNotes = notes.trim().take(1500)
            val safeActivityPhotos = sanitizePhotos(activityPhotos)
            val safeNotesPhotos = sanitizePhotos(notesPhotos)

            val docRef = journalsCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "dateMillis" to safeDate,
                "className" to cleanClass,
                "lessonHour" to cleanHour,
                "material" to cleanMaterial,
                "activity" to cleanActivity,
                "activityPhotos" to safeActivityPhotos,
                "notes" to cleanNotes,
                "notesPhotos" to safeNotesPhotos,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateJournal(
        journalId: String,
        dateMillis: Long,
        className: String,
        lessonHour: String,
        material: String,
        activity: String,
        activityPhotos: List<String>,
        notes: String,
        notesPhotos: List<String>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journals/$journalId"
        return try {
            val uid = requireUserId()
            require(journalId.isNotBlank()) { "ID jurnal tidak valid." }
            val safeDate = dateMillis.coerceIn(1L, 4102444800000L)
            val cleanClass = className.trim().take(50)
            require(cleanClass.isNotEmpty()) { "Kelas wajib diisi." }
            val cleanHour = lessonHour.trim().take(30)
            require(cleanHour.isNotEmpty()) { "Jam ke- wajib diisi." }
            val cleanMaterial = material.trim().take(200)
            require(cleanMaterial.isNotEmpty()) { "Materi wajib diisi." }
            val cleanActivity = activity.trim().take(1500)
            val cleanNotes = notes.trim().take(1500)
            val safeActivityPhotos = sanitizePhotos(activityPhotos)
            val safeNotesPhotos = sanitizePhotos(notesPhotos)

            val docRef = journalsCol(uid).document(journalId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "dateMillis" to safeDate,
                    "className" to cleanClass,
                    "lessonHour" to cleanHour,
                    "material" to cleanMaterial,
                    "activity" to cleanActivity,
                    "activityPhotos" to safeActivityPhotos,
                    "notes" to cleanNotes,
                    "notesPhotos" to safeNotesPhotos,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteJournal(journalId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journals/$journalId"
        return try {
            val uid = requireUserId()
            require(journalId.isNotBlank()) { "ID jurnal tidak valid." }
            val docRef = journalsCol(uid).document(journalId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteJournalsBatch(journalIds: List<String>): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journals"
        return try {
            val uid = requireUserId()
            val validIds = journalIds.filter { it.isNotBlank() }.distinct()
            require(validIds.isNotEmpty()) { "Tidak ada jurnal yang dipilih untuk dihapus." }
            docPath = "users/$uid/journals"

            validIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(journalsCol(uid).document(id)) }
                batch.commit().await()
            }
            Result.success(validIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- ATTENDANCE MUTATIONS ---

    suspend fun upsertAttendance(
        dateKey: String,
        dateMillis: Long,
        student: Student,
        status: AttendanceStatus,
        notes: String,
        existsInStore: Boolean
    ): Result<Unit> {
        val docId = attendanceDocumentId(dateKey, student.id)
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendance/$docId"
        return try {
            val uid = requireUserId()
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Tanggal tidak valid." }
            require(student.id.isNotBlank()) { "ID siswa tidak valid." }
            val safeDate = dateMillis.coerceIn(1L, 4102444800000L)
            val cleanClass = student.className.trim().ifBlank { "Kelas A" }.take(50)
            val cleanName = student.name.trim().ifBlank { "Siswa" }.take(100)
            val cleanNotes = notes.trim().take(200)

            val docRef = attendanceCol(uid).document(docId)
            docPath = docRef.path
            if (existsInStore) {
                docRef.update(
                    mapOf(
                        "dateMillis" to safeDate,
                        "className" to cleanClass,
                        "studentName" to cleanName,
                        "status" to status.name,
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "dateKey" to dateKey,
                        "dateMillis" to safeDate,
                        "className" to cleanClass,
                        "studentId" to student.id,
                        "studentName" to cleanName,
                        "status" to status.name,
                        "notes" to cleanNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existsInStore) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun markAllAttendanceBatch(
        dateKey: String,
        dateMillis: Long,
        students: List<Student>,
        status: AttendanceStatus,
        existingAttendanceIds: Set<String>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendance"
        return try {
            val uid = requireUserId()
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Tanggal tidak valid." }
            require(students.isNotEmpty()) { "Tidak ada siswa untuk diabsen." }
            docPath = "users/$uid/attendance"
            val safeDate = dateMillis.coerceIn(1L, 4102444800000L)

            students.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { student ->
                    val docId = attendanceDocumentId(dateKey, student.id)
                    val docRef = attendanceCol(uid).document(docId)
                    val cleanClass = student.className.trim().ifBlank { "Kelas A" }.take(50)
                    val cleanName = student.name.trim().ifBlank { "Siswa" }.take(100)
                    if (docId in existingAttendanceIds) {
                        batch.update(
                            docRef,
                            mapOf(
                                "dateMillis" to safeDate,
                                "className" to cleanClass,
                                "studentName" to cleanName,
                                "status" to status.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            docRef,
                            mapOf(
                                "userId" to uid,
                                "dateKey" to dateKey,
                                "dateMillis" to safeDate,
                                "className" to cleanClass,
                                "studentId" to student.id,
                                "studentName" to cleanName,
                                "status" to status.name,
                                "notes" to "",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }
            Result.success(students.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAttendanceBatch(
        dateKey: String,
        studentIds: List<String>
    ): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/attendance"
        return try {
            val uid = requireUserId()
            val validIds = studentIds.filter { it.isNotBlank() }.distinct()
            require(validIds.isNotEmpty()) { "Tidak ada data absensi yang dipilih untuk dihapus." }
            docPath = "users/$uid/attendance"

            validIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { studentId ->
                    batch.delete(attendanceCol(uid).document(attendanceDocumentId(dateKey, studentId)))
                }
                batch.commit().await()
            }
            Result.success(validIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- TEACHING SCHEDULE MUTATIONS ---

    suspend fun addSchedule(
        dayOfWeek: Int,
        className: String,
        startPeriod: Int,
        endPeriod: Int,
        subject: String,
        reminderHour: Int,
        reminderMinute: Int,
        reminderEnabled: Boolean,
        notes: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/schedules"
        return try {
            val uid = requireUserId()
            val safeDay = dayOfWeek.coerceIn(1, 7)
            val cleanClass = className.trim().take(50)
            require(cleanClass.isNotEmpty()) { "Kelas wajib diisi." }
            val safeStart = startPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)
            val safeEnd = endPeriod.coerceIn(safeStart, BellScheduleConfig.MAX_ALLOWED_PERIODS)
            val cleanHour = BellScheduleConfig.formatPeriodRangeLabel(safeStart, safeEnd)
            val cleanSubject = subject.trim().take(80)
            val safeHour = reminderHour.coerceIn(0, 23)
            val safeMinute = reminderMinute.coerceIn(0, 59)
            val cleanNotes = notes.trim().take(200)

            val docRef = schedulesCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "dayOfWeek" to safeDay,
                "className" to cleanClass,
                "lessonHour" to cleanHour,
                "startPeriod" to safeStart,
                "endPeriod" to safeEnd,
                "subject" to cleanSubject,
                "reminderHour" to safeHour,
                "reminderMinute" to safeMinute,
                "reminderEnabled" to reminderEnabled,
                "notes" to cleanNotes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateSchedule(
        scheduleId: String,
        dayOfWeek: Int,
        className: String,
        startPeriod: Int,
        endPeriod: Int,
        subject: String,
        reminderHour: Int,
        reminderMinute: Int,
        reminderEnabled: Boolean,
        notes: String
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/schedules/$scheduleId"
        return try {
            val uid = requireUserId()
            require(scheduleId.isNotBlank()) { "ID jadwal tidak valid." }
            val safeDay = dayOfWeek.coerceIn(1, 7)
            val cleanClass = className.trim().take(50)
            require(cleanClass.isNotEmpty()) { "Kelas wajib diisi." }
            val safeStart = startPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)
            val safeEnd = endPeriod.coerceIn(safeStart, BellScheduleConfig.MAX_ALLOWED_PERIODS)
            val cleanHour = BellScheduleConfig.formatPeriodRangeLabel(safeStart, safeEnd)
            val cleanSubject = subject.trim().take(80)
            val safeHour = reminderHour.coerceIn(0, 23)
            val safeMinute = reminderMinute.coerceIn(0, 59)
            val cleanNotes = notes.trim().take(200)

            val docRef = schedulesCol(uid).document(scheduleId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "dayOfWeek" to safeDay,
                    "className" to cleanClass,
                    "lessonHour" to cleanHour,
                    "startPeriod" to safeStart,
                    "endPeriod" to safeEnd,
                    "subject" to cleanSubject,
                    "reminderHour" to safeHour,
                    "reminderMinute" to safeMinute,
                    "reminderEnabled" to reminderEnabled,
                    "notes" to cleanNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleScheduleReminder(scheduleId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/schedules/$scheduleId"
        return try {
            val uid = requireUserId()
            require(scheduleId.isNotBlank()) { "ID jadwal tidak valid." }
            val docRef = schedulesCol(uid).document(scheduleId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "reminderEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSchedule(scheduleId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/schedules/$scheduleId"
        return try {
            val uid = requireUserId()
            require(scheduleId.isNotBlank()) { "ID jadwal tidak valid." }
            val docRef = schedulesCol(uid).document(scheduleId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSchedulesBatch(scheduleIds: List<String>): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/schedules"
        return try {
            val uid = requireUserId()
            val validIds = scheduleIds.filter { it.isNotBlank() }.distinct()
            require(validIds.isNotEmpty()) { "Tidak ada jadwal yang dipilih untuk dihapus." }
            docPath = "users/$uid/schedules"

            validIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(schedulesCol(uid).document(id)) }
                batch.commit().await()
            }
            Result.success(validIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- BELL SCHEDULE SETTINGS MUTATION ---

    suspend fun saveBellSchedule(config: BellScheduleConfig): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/$BELL_SCHEDULE_DOC_ID"
        return try {
            val uid = requireUserId()
            val docRef = bellScheduleDoc(uid)
            docPath = docRef.path
            val safeMax = config.safeMaxPeriods
            val periodSlots = config.toPeriodStorageList()
            require(periodSlots.isNotEmpty()) { "Minimal 1 jam pelajaran harus diatur." }
            val breakSlots = config.toBreakStorageList()
            val dayOverrides = config.toDayOverridesStorageList()

            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "maxPeriods" to safeMax,
                        "periodSlots" to periodSlots,
                        "breakSlots" to breakSlots,
                        "dayOverrides" to dayOverrides,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "maxPeriods" to safeMax,
                        "periodSlots" to periodSlots,
                        "breakSlots" to breakSlots,
                        "dayOverrides" to dayOverrides,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- GENERAL SETTINGS (MADRASAH & GURU PROFILE) MUTATION ---

    suspend fun saveGeneralSettings(settings: GeneralSettings): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/$GENERAL_SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId()
            val docRef = generalSettingsDoc(uid)
            docPath = docRef.path

            val cleanSchoolName = settings.schoolName.trim().take(120)
            val cleanIdentifier = settings.schoolIdentifier.trim().take(40)
            val cleanAddress = settings.schoolAddress.trim().take(250)
            val cleanLogo = settings.logoBase64.trim().let { if (it.length <= 150000) it else "" }
            val cleanPrincipalName = settings.principalName.trim().take(100)
            val cleanPrincipalNip = settings.principalNip.trim().take(40)
            val cleanTeacherName = settings.teacherName.trim().take(100)
            val cleanTeacherNip = settings.teacherNip.trim().take(40)
            val cleanAssignments = settings.subjectAssignments
                .map { a ->
                    SubjectAssignment(
                        subject = a.subject.trim().take(80),
                        classes = a.classes.map { it.trim().take(50) }.filter { it.isNotEmpty() }.distinct()
                    )
                }
                .filter { it.subject.isNotEmpty() }
                .take(GeneralSettings.MAX_SUBJECT_ASSIGNMENTS)
            val assignmentStorageList = cleanAssignments.map { it.toStorageString() }
            val cleanSubject = cleanAssignments
                .map { it.subject }
                .distinct()
                .joinToString(", ")
                .ifBlank { settings.subjectTaught.trim() }
                .take(100)
            val cleanClasses = cleanAssignments
                .flatMap { it.classes }
                .distinct()
                .joinToString(", ")
                .ifBlank { settings.classesTaught.trim() }
                .take(150)
            val cleanAcademicYear = settings.academicYear.trim().take(25)
            val cleanSemester = settings.semester.trim().take(25)

            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "schoolName" to cleanSchoolName,
                        "schoolIdentifier" to cleanIdentifier,
                        "schoolAddress" to cleanAddress,
                        "logoBase64" to cleanLogo,
                        "principalName" to cleanPrincipalName,
                        "principalNip" to cleanPrincipalNip,
                        "teacherName" to cleanTeacherName,
                        "teacherNip" to cleanTeacherNip,
                        "subjectTaught" to cleanSubject,
                        "classesTaught" to cleanClasses,
                        "subjectAssignments" to assignmentStorageList,
                        "academicYear" to cleanAcademicYear,
                        "semester" to cleanSemester,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "schoolName" to cleanSchoolName,
                        "schoolIdentifier" to cleanIdentifier,
                        "schoolAddress" to cleanAddress,
                        "logoBase64" to cleanLogo,
                        "principalName" to cleanPrincipalName,
                        "principalNip" to cleanPrincipalNip,
                        "teacherName" to cleanTeacherName,
                        "teacherNip" to cleanTeacherNip,
                        "subjectTaught" to cleanSubject,
                        "classesTaught" to cleanClasses,
                        "subjectAssignments" to assignmentStorageList,
                        "academicYear" to cleanAcademicYear,
                        "semester" to cleanSemester,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- HOLIDAY SETTINGS MUTATION ---

    suspend fun saveHolidaySettings(config: HolidayConfig): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/$HOLIDAY_SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId()
            val docRef = holidaySettingsDoc(uid)
            docPath = docRef.path

            val cleanWeeklyOffDays = config.sortedWeeklyOffDays
            val cleanEntries = config.toEntriesStorageList()

            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "weeklyOffDays" to cleanWeeklyOffDays,
                        "entries" to cleanEntries,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "weeklyOffDays" to cleanWeeklyOffDays,
                        "entries" to cleanEntries,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- TEACHER ALARMS MUTATIONS ---

    suspend fun addAlarm(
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
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Judul alarm tidak boleh kosong." }
            val cleanDays = activeDays.filter { it in 1..7 }.distinct().sorted()
            val docRef = alarmsCol(uid).document()
            docPath = docRef.path

            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to cleanTitle,
                    "category" to category.name,
                    "hour" to hour.coerceIn(0, 23),
                    "minute" to minute.coerceIn(0, 59),
                    "activeDays" to cleanDays,
                    "enabled" to enabled,
                    "snoozeMinutes" to snoozeMinutes.coerceIn(1, 60),
                    "soundUri" to soundUri.trim().take(500),
                    "soundTitle" to soundTitle.trim().ifBlank { "Default Alarm HP" }.take(100),
                    "skipHolidays" to skipHolidays,
                    "vibrate" to vibrate,
                    "notes" to notes.trim().take(150),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateAlarm(
        alarmId: String,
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
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Judul alarm tidak boleh kosong." }
            val cleanDays = activeDays.filter { it in 1..7 }.distinct().sorted()
            val docRef = alarmsCol(uid).document(alarmId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "category" to category.name,
                    "hour" to hour.coerceIn(0, 23),
                    "minute" to minute.coerceIn(0, 59),
                    "activeDays" to cleanDays,
                    "enabled" to enabled,
                    "snoozeMinutes" to snoozeMinutes.coerceIn(1, 60),
                    "soundUri" to soundUri.trim().take(500),
                    "soundTitle" to soundTitle.trim().ifBlank { "Default Alarm HP" }.take(100),
                    "skipHolidays" to skipHolidays,
                    "vibrate" to vibrate,
                    "notes" to notes.trim().take(150),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAlarmEnabled(alarmId: String, enabled: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            val docRef = alarmsCol(uid).document(alarmId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAlarm(alarmId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms/$alarmId"
        return try {
            val uid = requireUserId()
            val docRef = alarmsCol(uid).document(alarmId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun createStarterAlarms(): Result<Int> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/alarms"
        return try {
            val uid = requireUserId()
            val presets = listOf(
                AlarmCategory.BERANGKAT,
                AlarmCategory.ABSEN_MASUK,
                AlarmCategory.ABSEN_PULANG
            )
            val batch = db.batch()
            presets.forEach { cat ->
                val ref = alarmsCol(uid).document()
                docPath = ref.path
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "title" to cat.defaultTitle,
                        "category" to cat.name,
                        "hour" to cat.defaultHour,
                        "minute" to cat.defaultMinute,
                        "activeDays" to listOf(1, 2, 3, 4, 5, 6),
                        "enabled" to true,
                        "snoozeMinutes" to 10,
                        "soundUri" to "",
                        "soundTitle" to "Default Alarm HP",
                        "skipHolidays" to true,
                        "vibrate" to true,
                        "notes" to cat.defaultNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(presets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- BACKUP RESTORE & CROSS-DEVICE SYNC ---

    suspend fun forceSyncFromServer(): Result<Long> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            // Force server round-trip across user collections so local Firestore cache matches cloud across devices
            studentsCol(uid).get(Source.SERVER).await()
            assessmentsCol(uid).get(Source.SERVER).await()
            gradesCol(uid).get(Source.SERVER).await()
            journalsCol(uid).get(Source.SERVER).await()
            attendanceCol(uid).get(Source.SERVER).await()
            schedulesCol(uid).get(Source.SERVER).await()
            alarmsCol(uid).get(Source.SERVER).await()
            generalSettingsDoc(uid).get(Source.SERVER).await()
            bellScheduleDoc(uid).get(Source.SERVER).await()
            holidaySettingsDoc(uid).get(Source.SERVER).await()
            Result.success(System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, docPath)
            Result.failure(e)
        }
    }

    suspend fun restoreBackup(
        payload: ParsedBackupPayload,
        mode: RestoreMode
    ): Result<RestoreStats> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"

            // Fetch existing IDs per collection so we strictly respect create vs update Firestore rules
            val existingStudentIds = studentsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingAssessmentIds = assessmentsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingGradeIds = gradesCol(uid).get().await().documents.map { it.id }.toSet()
            val existingJournalIds = journalsCol(uid).get().await().documents.map { it.id }.toSet()
            val existingAttendanceIds = attendanceCol(uid).get().await().documents.map { it.id }.toSet()
            val existingScheduleIds = schedulesCol(uid).get().await().documents.map { it.id }.toSet()
            val existingAlarmIds = alarmsCol(uid).get().await().documents.map { it.id }.toSet()

            if (mode == RestoreMode.REPLACE_ALL) {
                val allDeleteRefs = buildList {
                    existingStudentIds.forEach { add(studentsCol(uid).document(it)) }
                    existingAssessmentIds.forEach { add(assessmentsCol(uid).document(it)) }
                    existingGradeIds.forEach { add(gradesCol(uid).document(it)) }
                    existingJournalIds.forEach { add(journalsCol(uid).document(it)) }
                    existingAttendanceIds.forEach { add(attendanceCol(uid).document(it)) }
                    existingScheduleIds.forEach { add(schedulesCol(uid).document(it)) }
                    existingAlarmIds.forEach { add(alarmsCol(uid).document(it)) }
                }
                allDeleteRefs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { ref -> batch.delete(ref) }
                    batch.commit().await()
                }
            }

            val mergeExistingStudents = if (mode == RestoreMode.MERGE) existingStudentIds else emptySet()
            val mergeExistingAssessments = if (mode == RestoreMode.MERGE) existingAssessmentIds else emptySet()
            val mergeExistingGrades = if (mode == RestoreMode.MERGE) existingGradeIds else emptySet()
            val mergeExistingJournals = if (mode == RestoreMode.MERGE) existingJournalIds else emptySet()
            val mergeExistingAttendance = if (mode == RestoreMode.MERGE) existingAttendanceIds else emptySet()
            val mergeExistingSchedules = if (mode == RestoreMode.MERGE) existingScheduleIds else emptySet()
            val mergeExistingAlarms = if (mode == RestoreMode.MERGE) existingAlarmIds else emptySet()

            // 1. Students
            docPath = "users/$uid/students"
            payload.students.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { s ->
                    val ref = studentsCol(uid).document(s.id)
                    if (s.id in mergeExistingStudents) {
                        batch.update(
                            ref,
                            mapOf(
                                "name" to s.name,
                                "nis" to s.nis,
                                "className" to s.className,
                                "orderIndex" to s.orderIndex,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "name" to s.name,
                                "nis" to s.nis,
                                "className" to s.className,
                                "orderIndex" to s.orderIndex,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }

            // 2. Assessments
            docPath = "users/$uid/assessments"
            payload.assessments.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { a ->
                    val ref = assessmentsCol(uid).document(a.id)
                    if (a.id in mergeExistingAssessments) {
                        batch.update(
                            ref,
                            mapOf(
                                "title" to a.title,
                                "description" to a.description,
                                "category" to a.categoryEnum.name,
                                "scaleType" to a.scaleTypeEnum.name,
                                "criteriaLabels" to a.criteriaLabels,
                                "weight" to a.weight,
                                "kkm" to a.kkm,
                                "className" to a.className,
                                "orderIndex" to a.orderIndex,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "title" to a.title,
                                "description" to a.description,
                                "category" to a.categoryEnum.name,
                                "scaleType" to a.scaleTypeEnum.name,
                                "criteriaLabels" to a.criteriaLabels,
                                "weight" to a.weight,
                                "kkm" to a.kkm,
                                "className" to a.className,
                                "orderIndex" to a.orderIndex,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }

            // 3. Grades
            docPath = "users/$uid/grades"
            payload.grades.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { g ->
                    val gradeId = gradeDocumentId(g.assessmentId, g.studentId)
                    val ref = gradesCol(uid).document(gradeId)
                    if (gradeId in mergeExistingGrades) {
                        batch.update(
                            ref,
                            mapOf(
                                "rawValue" to g.rawValue,
                                "normalizedScore" to g.normalizedScore,
                                "notes" to g.notes,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "assessmentId" to g.assessmentId,
                                "studentId" to g.studentId,
                                "rawValue" to g.rawValue,
                                "normalizedScore" to g.normalizedScore,
                                "notes" to g.notes,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }

            // 4. Journals (smaller chunk size because journals may include compressed Base64 photos)
            docPath = "users/$uid/journals"
            payload.journals.chunked(50).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { j ->
                    val ref = journalsCol(uid).document(j.id)
                    val safeActPhotos = sanitizePhotos(j.activityPhotos)
                    val safeNotePhotos = sanitizePhotos(j.notesPhotos)
                    if (j.id in mergeExistingJournals) {
                        batch.update(
                            ref,
                            mapOf(
                                "dateMillis" to j.dateMillis,
                                "className" to j.className,
                                "lessonHour" to j.lessonHour,
                                "material" to j.material,
                                "activity" to j.activity,
                                "activityPhotos" to safeActPhotos,
                                "notes" to j.notes,
                                "notesPhotos" to safeNotePhotos,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "dateMillis" to j.dateMillis,
                                "className" to j.className,
                                "lessonHour" to j.lessonHour,
                                "material" to j.material,
                                "activity" to j.activity,
                                "activityPhotos" to safeActPhotos,
                                "notes" to j.notes,
                                "notesPhotos" to safeNotePhotos,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }

            // 5. Attendance
            docPath = "users/$uid/attendance"
            payload.attendance.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { r ->
                    val docId = attendanceDocumentId(r.dateKey, r.studentId)
                    val ref = attendanceCol(uid).document(docId)
                    if (docId in mergeExistingAttendance) {
                        batch.update(
                            ref,
                            mapOf(
                                "dateMillis" to r.dateMillis,
                                "className" to r.className,
                                "studentName" to r.studentName,
                                "status" to r.statusEnum.name,
                                "notes" to r.notes,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "dateKey" to r.dateKey,
                                "dateMillis" to r.dateMillis,
                                "className" to r.className,
                                "studentId" to r.studentId,
                                "studentName" to r.studentName,
                                "status" to r.statusEnum.name,
                                "notes" to r.notes,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }

            // 6. Teaching Schedules
            docPath = "users/$uid/schedules"
            payload.schedules.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { sc ->
                    val ref = schedulesCol(uid).document(sc.id)
                    val safeStart = sc.resolvedStartPeriod.coerceIn(0, BellScheduleConfig.MAX_ALLOWED_PERIODS)
                    val safeEnd = sc.resolvedEndPeriod.coerceIn(safeStart, BellScheduleConfig.MAX_ALLOWED_PERIODS)
                    if (sc.id in mergeExistingSchedules) {
                        batch.update(
                            ref,
                            mapOf(
                                "dayOfWeek" to sc.dayOfWeek,
                                "className" to sc.className,
                                "lessonHour" to sc.lessonHour,
                                "startPeriod" to safeStart,
                                "endPeriod" to safeEnd,
                                "subject" to sc.subject,
                                "reminderHour" to sc.reminderHour,
                                "reminderMinute" to sc.reminderMinute,
                                "reminderEnabled" to sc.reminderEnabled,
                                "notes" to sc.notes,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "dayOfWeek" to sc.dayOfWeek,
                                "className" to sc.className,
                                "lessonHour" to sc.lessonHour,
                                "startPeriod" to safeStart,
                                "endPeriod" to safeEnd,
                                "subject" to sc.subject,
                                "reminderHour" to sc.reminderHour,
                                "reminderMinute" to sc.reminderMinute,
                                "reminderEnabled" to sc.reminderEnabled,
                                "notes" to sc.notes,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }

            // 7. Teacher Alarms
            docPath = "users/$uid/alarms"
            payload.alarms.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { al ->
                    val ref = alarmsCol(uid).document(al.id)
                    if (al.id in mergeExistingAlarms) {
                        batch.update(
                            ref,
                            mapOf(
                                "title" to al.title,
                                "category" to al.categoryEnum.name,
                                "hour" to al.hour,
                                "minute" to al.minute,
                                "activeDays" to al.sortedActiveDays,
                                "enabled" to al.enabled,
                                "snoozeMinutes" to al.safeSnoozeMinutes,
                                "soundUri" to al.soundUri,
                                "soundTitle" to al.displaySoundTitle,
                                "skipHolidays" to al.skipHolidays,
                                "vibrate" to al.vibrate,
                                "notes" to al.notes,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "title" to al.title,
                                "category" to al.categoryEnum.name,
                                "hour" to al.hour,
                                "minute" to al.minute,
                                "activeDays" to al.sortedActiveDays,
                                "enabled" to al.enabled,
                                "snoozeMinutes" to al.safeSnoozeMinutes,
                                "soundUri" to al.soundUri,
                                "soundTitle" to al.displaySoundTitle,
                                "skipHolidays" to al.skipHolidays,
                                "vibrate" to al.vibrate,
                                "notes" to al.notes,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                batch.commit().await()
            }

            // 8. Settings documents
            var settingsCount = 0
            payload.generalSettings?.let { gs ->
                saveGeneralSettings(gs).getOrThrow()
                settingsCount++
            }
            payload.bellSchedule?.let { bell ->
                saveBellSchedule(bell).getOrThrow()
                settingsCount++
            }
            payload.holidayConfig?.let { holiday ->
                saveHolidaySettings(holiday).getOrThrow()
                settingsCount++
            }

            Result.success(
                RestoreStats(
                    studentsRestored = payload.students.size,
                    assessmentsRestored = payload.assessments.size,
                    gradesRestored = payload.grades.size,
                    attendanceRestored = payload.attendance.size,
                    journalsRestored = payload.journals.size,
                    schedulesRestored = payload.schedules.size,
                    alarmsRestored = payload.alarms.size,
                    settingsRestored = settingsCount
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    companion object {
        const val BELL_SCHEDULE_DOC_ID = "bell_schedule"
        const val GENERAL_SETTINGS_DOC_ID = "general"
        const val HOLIDAY_SETTINGS_DOC_ID = "holidays"

        fun gradeDocumentId(assessmentId: String, studentId: String): String =
            "${assessmentId}_${studentId}"

        fun attendanceDocumentId(dateKey: String, studentId: String): String =
            "${dateKey}_${studentId}"
    }
}
