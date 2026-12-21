package com.example.data

import java.util.Locale
import kotlin.math.roundToInt

object ScoreConverter {

    fun scale1To5To100(value: Int): Double = (value.coerceIn(1, 5) * 20).toDouble()

    fun checklistYesNoTo100(yes: Boolean): Double = if (yes) 100.0 else 0.0

    fun criteriaChecklistTo100(checkedIndices: Set<Int>, totalCriteria: Int): Double {
        if (totalCriteria <= 0) return 0.0
        val count = checkedIndices.count { it in 0 until totalCriteria }
        return ((count.toDouble() / totalCriteria.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    }

    fun encodeCriteriaBits(checkedIndices: Set<Int>, totalCriteria: Int): String {
        if (totalCriteria <= 0) return ""
        return (0 until totalCriteria).joinToString(",") { idx -> if (idx in checkedIndices) "1" else "0" }
    }

    fun decodeCriteriaBits(raw: String): Set<Int> {
        if (raw.isBlank()) return emptySet()
        return raw.split(",")
            .mapIndexedNotNull { index, token ->
                val trimmed = token.trim().lowercase(Locale.ROOT)
                if (trimmed == "1" || trimmed == "ya" || trimmed == "true" || trimmed == "v") index else null
            }
            .toSet()
    }

    fun letterTo100(letter: String): Double = when (letter.trim().uppercase(Locale.ROOT)) {
        "A+" -> 100.0
        "A" -> 95.0
        "A-" -> 90.0
        "B+" -> 86.0
        "B" -> 82.0
        "B-" -> 78.0
        "C+" -> 74.0
        "C" -> 70.0
        "C-" -> 65.0
        "D" -> 55.0
        "E", "F" -> 40.0
        else -> 0.0
    }

    fun predicateForScore(score: Double?): String {
        if (score == null) return "-"
        return when {
            score >= 90.0 -> "A"
            score >= 80.0 -> "B"
            score >= 70.0 -> "C"
            score >= 60.0 -> "D"
            else -> "E"
        }
    }

    fun formatScore(score: Double?): String {
        if (score == null) return "—"
        val rounded = (score * 10.0).roundToInt() / 10.0
        return if (rounded % 1.0 == 0.0) {
            rounded.toInt().toString()
        } else {
            String.format(Locale.US, "%.1f", rounded)
        }
    }

    fun formatRawDisplay(scaleType: ScaleType, rawValue: String, normalizedScore: Double, criteriaCount: Int = 0): String {
        return when (scaleType) {
            ScaleType.SCALE_100 -> "${formatScore(normalizedScore)} / 100"
            ScaleType.SCALE_1_5 -> "Skala $rawValue → ${formatScore(normalizedScore)}"
            ScaleType.CHECKLIST_YES_NO -> {
                val isYes = rawValue.equals("YA", ignoreCase = true) || normalizedScore >= 50.0
                if (isYes) "Ya (100)" else "Tidak (0)"
            }
            ScaleType.CHECKLIST_CRITERIA -> {
                val checked = decodeCriteriaBits(rawValue).size
                val total = criteriaCount.coerceAtLeast(1)
                "$checked/$total terpenuhi (${formatScore(normalizedScore)})"
            }
            ScaleType.GRADE_LETTER -> "Predikat $rawValue (${formatScore(normalizedScore)})"
        }
    }

    /**
     * Parses arbitrary pasted/CSV grade text according to the assessment's ScaleType.
     * Returns Pair(canonicalRawValue, normalizedScore0to100) or null if unparseable.
     */
    fun parseRawGradeToken(
        token: String,
        scaleType: ScaleType,
        criteriaCount: Int
    ): Pair<String, Double>? {
        val cleaned = token.trim().replace(",", ".")
        if (cleaned.isEmpty()) return null
        val upper = cleaned.uppercase(Locale.ROOT)

        return when (scaleType) {
            ScaleType.SCALE_100 -> {
                val numeric = cleaned.toDoubleOrNull() ?: return null
                val bounded = numeric.coerceIn(0.0, 100.0)
                formatScore(bounded) to bounded
            }

            ScaleType.SCALE_1_5 -> {
                val numeric = cleaned.toDoubleOrNull() ?: return null
                if (numeric in 1.0..5.0) {
                    val intVal = numeric.roundToInt().coerceIn(1, 5)
                    intVal.toString() to scale1To5To100(intVal)
                } else if (numeric in 0.0..100.0) {
                    // Fallback: if teacher pasted 0-100 values into a 1-5 assessment
                    val mapped = (numeric / 20.0).roundToInt().coerceIn(1, 5)
                    mapped.toString() to numeric.coerceIn(0.0, 100.0)
                } else {
                    null
                }
            }

            ScaleType.CHECKLIST_YES_NO -> {
                when {
                    upper in setOf("YA", "Y", "YES", "TRUE", "1", "V", "✓", "✔", "TUNTAS", "HADIR", "OK", "100") ->
                        "YA" to 100.0
                    upper in setOf("TIDAK", "TDK", "T", "NO", "N", "FALSE", "0", "X", "✕", "✗", "BELUM", "-") ->
                        "TIDAK" to 0.0
                    else -> {
                        val num = cleaned.toDoubleOrNull() ?: return null
                        if (num >= 50.0) "YA" to 100.0 else "TIDAK" to 0.0
                    }
                }
            }

            ScaleType.CHECKLIST_CRITERIA -> {
                val total = criteriaCount.coerceAtLeast(1)
                // Support "1;1;0;1" or "1|1|0|1" or "3/4" or direct numeric 0-100
                if (cleaned.contains("/") && cleaned.split("/").size == 2) {
                    val parts = cleaned.split("/")
                    val done = parts[0].trim().toIntOrNull()?.coerceIn(0, total) ?: return null
                    val bits = (0 until total).joinToString(",") { if (it < done) "1" else "0" }
                    return bits to ((done.toDouble() / total.toDouble()) * 100.0).coerceIn(0.0, 100.0)
                }
                val bitTokens = token.trim().split(Regex("[;,|/\\s]+")).filter { it.isNotBlank() }
                if (bitTokens.size >= 2 && bitTokens.all { it.lowercase(Locale.ROOT) in setOf("1", "0", "ya", "tidak", "y", "t", "v", "x") }) {
                    val checked = bitTokens.mapIndexedNotNull { i, v ->
                        if (i < total && v.lowercase(Locale.ROOT) in setOf("1", "ya", "y", "v")) i else null
                    }.toSet()
                    return encodeCriteriaBits(checked, total) to criteriaChecklistTo100(checked, total)
                }
                val numeric = cleaned.toDoubleOrNull() ?: return null
                if (numeric <= total.toDouble() && numeric >= 0.0 && numeric % 1.0 == 0.0 && total > 1 && numeric <= 10.0) {
                    val done = numeric.toInt().coerceIn(0, total)
                    val bits = (0 until total).joinToString(",") { if (it < done) "1" else "0" }
                    bits to ((done.toDouble() / total.toDouble()) * 100.0).coerceIn(0.0, 100.0)
                } else {
                    val bounded = numeric.coerceIn(0.0, 100.0)
                    val done = ((bounded / 100.0) * total).roundToInt().coerceIn(0, total)
                    val bits = (0 until total).joinToString(",") { if (it < done) "1" else "0" }
                    bits to bounded
                }
            }

            ScaleType.GRADE_LETTER -> {
                if (upper in setOf("A+", "A", "A-", "B+", "B", "B-", "C+", "C", "C-", "D", "E", "F")) {
                    val normalizedLetter = if (upper == "F") "E" else upper.take(1)
                    normalizedLetter to letterTo100(upper)
                } else {
                    val numeric = cleaned.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: return null
                    val pred = predicateForScore(numeric)
                    pred to numeric
                }
            }
        }
    }
}

object ImportExportParsers {

    private val leadingNumberRegex = Regex("^\\s*\\d{1,3}[.)\\-]\\s+")
    private val headerKeywords = setOf("nama", "name", "siswa", "student", "nis", "nisn", "no", "kelas", "class", "nilai", "score", "skor")

    /**
     * Parses pasted text or CSV/TXT file content into student rows.
     * Supports:
     * - "Ahmad Fauzi"
     * - "1. Ahmad Fauzi"
     * - "2024001, Ahmad Fauzi, X IPA 1"
     * - "Ahmad Fauzi\t2024001\tX IPA 1"
     * - "NIS;Nama;Kelas" (auto-skips header row)
     */
    fun parseStudents(rawText: String, defaultClassName: String): List<ParsedStudentRow> {
        val safeDefaultClass = defaultClassName.trim().ifBlank { "Kelas A" }.take(50)
        val lines = rawText
            .replace("\uFEFF", "") // Strip UTF-8 BOM
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (lines.isEmpty()) return emptyList()

        val result = mutableListOf<ParsedStudentRow>()
        for ((index, rawLine) in lines.withIndex()) {
            val cols = splitColumns(rawLine)
            if (cols.isEmpty()) continue

            // Skip header row if first line matches common column headers
            if (index == 0 && isHeaderRow(cols)) continue

            when (cols.size) {
                1 -> {
                    val cleanName = stripLeadingNumber(cols[0]).take(100)
                    if (cleanName.isNotBlank()) {
                        result.add(ParsedStudentRow(name = cleanName, nis = "", className = safeDefaultClass))
                    }
                }
                2 -> {
                    val c0 = cols[0].trim()
                    val c1 = cols[1].trim()
                    // Detect whether first column is NIS/number or Name
                    val (nis, name) = if (looksLikeIdentifier(c0) && !looksLikeIdentifier(c1)) {
                        c0 to c1
                    } else if (looksLikeIdentifier(c1) && !looksLikeIdentifier(c0)) {
                        c1 to c0
                    } else {
                        "" to stripLeadingNumber(c0)
                    }
                    val cleanName = stripLeadingNumber(name).take(100)
                    if (cleanName.isNotBlank()) {
                        result.add(
                            ParsedStudentRow(
                                name = cleanName,
                                nis = nis.take(40),
                                className = safeDefaultClass
                            )
                        )
                    }
                }
                else -> {
                    // 3+ columns: handle "No, NIS, Nama, Kelas" or "NIS, Nama, Kelas" or "Nama, NIS, Kelas"
                    val trimmed = cols.map { it.trim() }
                    val parsed = if (trimmed.size >= 4 && trimmed[0].all { it.isDigit() } && trimmed[0].length <= 3) {
                        // Format: No, NIS, Nama, Kelas
                        Triple(trimmed[2], trimmed[1], trimmed[3].ifBlank { safeDefaultClass })
                    } else if (looksLikeIdentifier(trimmed[0]) && !looksLikeIdentifier(trimmed[1])) {
                        // Format: NIS, Nama, Kelas
                        Triple(trimmed[1], trimmed[0], trimmed[2].ifBlank { safeDefaultClass })
                    } else {
                        // Format: Nama, NIS, Kelas
                        Triple(trimmed[0], trimmed[1], trimmed[2].ifBlank { safeDefaultClass })
                    }
                    val cleanName = stripLeadingNumber(parsed.first).take(100)
                    if (cleanName.isNotBlank()) {
                        result.add(
                            ParsedStudentRow(
                                name = cleanName,
                                nis = parsed.second.take(40),
                                className = parsed.third.take(50)
                            )
                        )
                    }
                }
            }
        }
        return result
    }

    /**
     * Parses pasted text or CSV/TXT file content into student grade matches.
     * Supports:
     * 1. Single column of scores -> mapped sequentially to `students` order!
     * 2. Two+ columns (`NIS, Nilai` or `Nama, Nilai` or `No, Nama, Nilai`) -> matched by NIS or Name!
     */
    fun parseGrades(
        rawText: String,
        students: List<Student>,
        scaleType: ScaleType,
        criteriaCount: Int
    ): List<ParsedGradeRow> {
        if (students.isEmpty()) return emptyList()
        val lines = rawText
            .replace("\uFEFF", "")
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        if (lines.isEmpty()) return emptyList()

        val matched = mutableListOf<ParsedGradeRow>()
        val usedStudentIds = mutableSetOf<String>()
        var sequentialIndex = 0

        for ((lineIdx, rawLine) in lines.withIndex()) {
            val cols = splitColumns(rawLine)
            if (cols.isEmpty()) continue
            if (lineIdx == 0 && isHeaderRow(cols)) continue

            if (cols.size == 1) {
                // Single column: match sequentially by student order
                val token = cols[0].trim()
                val converted = ScoreConverter.parseRawGradeToken(token, scaleType, criteriaCount)
                if (converted != null && sequentialIndex < students.size) {
                    val student = students[sequentialIndex]
                    sequentialIndex++
                    if (usedStudentIds.add(student.id)) {
                        matched.add(
                            ParsedGradeRow(
                                student = student,
                                rawInput = token,
                                normalizedRawValue = converted.first,
                                normalizedScore = converted.second,
                                matchReason = "Urutan baris #${sequentialIndex}"
                            )
                        )
                    }
                }
            } else {
                // Multi-column: find the score token (typically last non-empty column) and match student by NIS or name
                val scoreToken = cols.last().trim()
                val converted = ScoreConverter.parseRawGradeToken(scoreToken, scaleType, criteriaCount)
                    ?: continue

                val keyColumns = cols.dropLast(1).map { stripLeadingNumber(it).trim() }.filter { it.isNotBlank() }
                val foundStudent = findMatchingStudent(keyColumns, students, usedStudentIds)

                if (foundStudent != null) {
                    usedStudentIds.add(foundStudent.id)
                    matched.add(
                        ParsedGradeRow(
                            student = foundStudent,
                            rawInput = scoreToken,
                            normalizedRawValue = converted.first,
                            normalizedScore = converted.second,
                            matchReason = "Cocok Nama/NIS"
                        )
                    )
                } else if (sequentialIndex < students.size) {
                    // Fallback to next unmatched student in order if key looks like row number only
                    val fallback = students.firstOrNull { it.id !in usedStudentIds }
                    if (fallback != null && keyColumns.all { it.all { ch -> ch.isDigit() } && it.length <= 3 }) {
                        usedStudentIds.add(fallback.id)
                        sequentialIndex++
                        matched.add(
                            ParsedGradeRow(
                                student = fallback,
                                rawInput = scoreToken,
                                normalizedRawValue = converted.first,
                                normalizedScore = converted.second,
                                matchReason = "No. urut"
                            )
                        )
                    }
                }
            }
        }
        return matched
    }

    private fun findMatchingStudent(
        keys: List<String>,
        students: List<Student>,
        usedIds: Set<String>
    ): Student? {
        val available = students.filter { it.id !in usedIds }
        // 1. Exact NIS match
        for (key in keys) {
            val nisMatch = available.firstOrNull {
                it.nis.isNotBlank() && it.nis.equals(key, ignoreCase = true)
            }
            if (nisMatch != null) return nisMatch
        }
        // 2. Exact name match
        for (key in keys) {
            val exactName = available.firstOrNull {
                it.name.equals(key, ignoreCase = true)
            }
            if (exactName != null) return exactName
        }
        // 3. Partial contains name match (minimum 3 chars)
        for (key in keys) {
            if (key.length >= 3) {
                val partial = available.firstOrNull {
                    it.name.contains(key, ignoreCase = true) || key.contains(it.name, ignoreCase = true)
                }
                if (partial != null) return partial
            }
        }
        return null
    }

    private fun splitColumns(line: String): List<String> {
        val delimiter = when {
            line.contains('\t') -> '\t'
            line.contains(';') -> ';'
            line.contains('|') -> '|'
            line.contains(',') -> ','
            else -> null
        }
        if (delimiter == null) return listOf(line.trim())

        // Quote-aware CSV split
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result.add(current.toString().trim())
        return result.filterIndexed { index, s -> s.isNotEmpty() || index < result.size - 1 }
    }

    private fun isHeaderRow(cols: List<String>): Boolean {
        val lowerCols = cols.map { it.trim().lowercase(Locale.ROOT) }
        return lowerCols.any { col -> headerKeywords.any { kw -> col == kw || col.startsWith("$kw ") } }
    }

    private fun looksLikeIdentifier(value: String): Boolean {
        val clean = value.trim()
        if (clean.isEmpty()) return false
        val digits = clean.count { it.isDigit() }
        return digits > 0 && digits.toDouble() / clean.length.toDouble() >= 0.6
    }

    private fun stripLeadingNumber(value: String): String {
        return value.replace(leadingNumberRegex, "").trim()
    }

    fun generateRecapCsv(
        recaps: List<StudentRecap>,
        assessments: List<Assessment>,
        gradesMap: Map<String, GradeRecord>
    ): String {
        val sb = StringBuilder()
        val assessmentCols = assessments.joinToString(",") { escapeCsv(it.displayTitle) }
        val header = buildString {
            append("No,NIS,Nama Siswa,Kelas")
            if (assessmentCols.isNotBlank()) {
                append(",")
                append(assessmentCols)
            }
            append(",Rata Tugas,Rata UH,UTS,UAS,Nilai Akhir,Predikat,Status")
        }
        sb.appendLine(header)

        recaps.forEachIndexed { index, recap ->
            sb.append("${index + 1},")
            sb.append("${escapeCsv(recap.student.nis)},")
            sb.append("${escapeCsv(recap.student.name)},")
            sb.append(escapeCsv(recap.student.className))
            assessments.forEach { assessment ->
                val grade = gradesMap["${assessment.id}_${recap.student.id}"]
                sb.append(",")
                sb.append(if (grade != null) ScoreConverter.formatScore(grade.normalizedScore) else "")
            }
            sb.append(",${ScoreConverter.formatScore(recap.tugasAvg).replace("—", "")}")
            sb.append(",${ScoreConverter.formatScore(recap.uhAvg).replace("—", "")}")
            sb.append(",${ScoreConverter.formatScore(recap.utsAvg).replace("—", "")}")
            sb.append(",${ScoreConverter.formatScore(recap.uasAvg).replace("—", "")}")
            sb.append(",${ScoreConverter.formatScore(recap.finalScore).replace("—", "")}")
            sb.append(",${recap.predicate}")
            sb.append(",${if (recap.finalScore == null) "Belum Dinilai" else if (recap.passedKkm) "Tuntas" else "Remedial"}")
            sb.appendLine()
        }
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }
}
