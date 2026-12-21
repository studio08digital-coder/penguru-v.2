package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccessAlarm
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.Assessment
import com.example.data.AssessmentCategory
import com.example.data.ScheduleDay
import com.example.data.ScoreConverter
import com.example.data.StudentRecap
import com.example.data.TeachingSchedule
import com.example.ui.GradebookSnapshot
import com.example.ui.components.CategoryPill
import com.example.ui.components.ClassFilterDropdown
import com.example.ui.components.EmptyStateIllustrationCard
import com.example.ui.components.FilterDropdown
import com.example.ui.components.ScalePill
import com.example.ui.components.ScoreBadge
import com.example.ui.components.UniformPaginationBar
import com.example.ui.components.rememberPaginationState
import com.example.ui.theme.DarkEmeraldSecondaryContainer
import com.example.ui.theme.DarkSlatePrimaryContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoScoreLarge
import com.example.ui.theme.MonoScoreMedium
import com.example.ui.theme.MonoScoreSmall
import com.example.ui.theme.SlateTealPrimary
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    teacherName: String,
    teacherEmail: String,
    snapshot: GradebookSnapshot,
    recaps: List<StudentRecap>,
    selectedClass: String,
    kkmThreshold: Double,
    onSelectClass: (String) -> Unit,
    onNavigateToStudents: () -> Unit,
    onNavigateToAssessments: () -> Unit,
    onNavigateToJournal: () -> Unit,
    onNavigateToAttendance: () -> Unit,
    onNavigateToSchedule: () -> Unit,
    onFillJournalFromSchedule: (TeachingSchedule) -> Unit,
    onOpenAssessment: (Assessment) -> Unit,
    onCreateStarterPack: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gradedRecaps = recaps.filter { it.finalScore != null }
    val classAverage = if (gradedRecaps.isNotEmpty()) {
        gradedRecaps.mapNotNull { it.finalScore }.average()
    } else null
    val passedCount = gradedRecaps.count { it.passedKkm }
    val passRate = if (gradedRecaps.isNotEmpty()) {
        (passedCount * 100) / gradedRecaps.size
    } else 0
    val remedialStudents = gradedRecaps.filter { !it.passedKkm }.sortedBy { it.finalScore }
    var selectedCategory by remember { mutableStateOf<AssessmentCategory?>(null) }
    val filteredAssessments = remember(snapshot.assessments, selectedCategory) {
        if (selectedCategory == null) snapshot.assessments
        else snapshot.assessments.filter { it.categoryEnum == selectedCategory }
    }
    val categoryOptions = remember { listOf<AssessmentCategory?>(null) + AssessmentCategory.entries }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val assessmentPagination = rememberPaginationState(
        totalItems = filteredAssessments.size,
        resetKey = selectedClass to selectedCategory
    )
    val pagedAssessments = assessmentPagination.slice(filteredAssessments)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Teacher header bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val general = snapshot.generalSettings
                    val headerOverline = general.schoolName.ifBlank { "Buku Nilai Digital" }
                    Text(
                        text = headerOverline,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = teacherName.ifBlank { "Halo, Guru" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleText = buildString {
                        val subjSummary = general.displaySubjectsSummary
                        val clsSummary = general.displayClassesSummary
                        if (subjSummary.isNotBlank()) {
                            append(subjSummary)
                            if (clsSummary.isNotBlank()) {
                                append(" • $clsSummary")
                            }
                        } else if (teacherEmail.isNotBlank()) {
                            append(teacherEmail)
                        }
                    }
                    if (subtitleText.isNotBlank()) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onSignOut,
                    modifier = Modifier.testTag("sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = stringResource(R.string.cd_sign_out),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Class filter dropdown
        if (snapshot.availableClasses.isNotEmpty()) {
            item {
                ClassFilterDropdown(
                    availableClasses = snapshot.availableClasses,
                    selectedClass = selectedClass,
                    onSelectClass = onSelectClass,
                    testTag = "home_class_filter_dropdown",
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Hero KPI Banner — high-contrast deep slate-teal to deep emerald in both Light and Dark themes
        item {
            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val heroStart = if (isDark) DarkSlatePrimaryContainer else SlateTealPrimary
            val heroEnd = if (isDark) DarkEmeraldSecondaryContainer else EmeraldSecondary
            val heroBorderColor = if (isDark) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                Color.Transparent
            }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                border = if (isDark) BorderStroke(1.dp, heroBorderColor) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(colors = listOf(heroStart, heroEnd)))
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Rata-Rata Nilai ($selectedClass)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = ScoreConverter.formatScore(classAverage),
                                        style = MonoScoreLarge.copy(fontSize = 36.spOrDefault()),
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "/ 100",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = "KKM ${ScoreConverter.formatScore(kkmThreshold)}",
                                        style = MonoScoreSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "$passRate% Tuntas",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White.copy(alpha = 0.94f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HeroMetricTile(
                                label = "Siswa",
                                value = recaps.size.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricTile(
                                label = "Penilaian",
                                value = snapshot.assessments.size.toString(),
                                modifier = Modifier.weight(1f)
                            )
                            HeroMetricTile(
                                label = "Nilai Masuk",
                                value = snapshot.grades.size.toString(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Quick Actions
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Aksi Cepat",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onNavigateToStudents,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_add_student_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GroupAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Input Siswa", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = onNavigateToAssessments,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_add_assessment_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddTask,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Penilaian", maxLines = 1)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onNavigateToAttendance,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_open_attendance_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FactCheck,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Absensi", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onNavigateToJournal,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_open_journal_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Jurnal", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onNavigateToSchedule,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("home_open_schedule_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Jadwal", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }

                // Today's Teaching Schedule & Journal Reminder Card
                val todayDay = remember { ScheduleDay.fromDateMillis(System.currentTimeMillis()) }
                val todaySchedules = remember(snapshot.schedules) { snapshot.schedulesForToday() }
                if (todaySchedules.isNotEmpty()) {
                    val pendingCount = todaySchedules.count { !snapshot.isJournalFilledForSchedule(it) }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (pendingCount > 0) {
                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (pendingCount > 0) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_today_schedule_reminder_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (pendingCount > 0) Icons.Filled.NotificationsActive else Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = if (pendingCount > 0) MaterialTheme.colorScheme.onTertiaryContainer
                                        else MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Pengingat Jurnal — ${todayDay.label}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (pendingCount > 0) MaterialTheme.colorScheme.onTertiaryContainer
                                            else MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = if (pendingCount > 0) {
                                                "$pendingCount dari ${todaySchedules.size} jadwal hari ini belum diisi jurnalnya"
                                            } else {
                                                "Semua ${todaySchedules.size} jurnal mengajar hari ini sudah lengkap!"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pendingCount > 0) MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                            else MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = onNavigateToSchedule,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Jadwal")
                                }
                            }

                            todaySchedules.forEach { schedule ->
                                val filled = snapshot.isJournalFilledForSchedule(schedule)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            val clockRange = schedule.clockRangeText(snapshot.bellSchedule)
                                            Text(
                                                text = "${schedule.className} • Jam ke-${schedule.formattedPeriodLabel}",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.AccessAlarm,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = buildString {
                                                        if (clockRange.isNotBlank()) {
                                                            append(clockRange)
                                                        } else {
                                                            append(schedule.formattedReminderTime)
                                                        }
                                                        if (schedule.subject.isNotBlank()) append(" • ${schedule.subject}")
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        if (filled) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = "Sudah Diisi",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                                )
                                            }
                                        } else {
                                            Button(
                                                onClick = { onFillJournalFromSchedule(schedule) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("home_fill_journal_${schedule.id}")
                                            ) {
                                                Text("Isi Jurnal", maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (snapshot.assessments.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mulai Instan dengan Paket Standar",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Otomatis buat Tugas 1–2, UH 1–3, UTS, dan UAS (skala 100, 1–5, & Ya/Tidak).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Button(
                                onClick = onCreateStarterPack,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary,
                                    contentColor = MaterialTheme.colorScheme.onTertiary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("home_starter_pack_button")
                            ) {
                                Text("Buat")
                            }
                        }
                    }
                }
            }
        }

        // Recent Assessments to grade
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daftar Penilaian",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (filteredAssessments.isNotEmpty()) {
                        Text(
                            text = "${filteredAssessments.size} item",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (snapshot.assessments.isNotEmpty()) {
                    FilterDropdown(
                        label = "Filter Kategori",
                        options = categoryOptions,
                        selectedOption = selectedCategory,
                        optionLabel = { cat ->
                            if (cat == null) "Semua Kategori (${snapshot.assessments.size})"
                            else "${cat.label} (${snapshot.assessments.count { it.categoryEnum == cat }})"
                        },
                        onOptionSelected = { selectedCategory = it },
                        leadingIcon = Icons.Filled.Category,
                        testTag = "home_category_filter_dropdown"
                    )
                }
            }
        }

        if (filteredAssessments.isEmpty()) {
            item {
                EmptyStateIllustrationCard(
                    title = if (snapshot.assessments.isEmpty()) "Belum Ada Penilaian" else "Kategori Masih Kosong",
                    subtitle = "Buat penilaian Tugas, UH, UTS, atau UAS dengan format rentang 0–100, skala 1–5, atau checklist Ya/Tidak.",
                    primaryActionLabel = if (snapshot.assessments.isEmpty()) "Buat Paket Standar (Tugas, UH, UTS, UAS)" else "Tampilkan Semua Kategori",
                    onPrimaryAction = if (snapshot.assessments.isEmpty()) onCreateStarterPack else ({ selectedCategory = null }),
                    secondaryActionLabel = if (snapshot.assessments.isEmpty()) "Buat Penilaian Manual" else null,
                    onSecondaryAction = if (snapshot.assessments.isEmpty()) onNavigateToAssessments else null,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        } else {
            item(key = "home_assessments_pagination_top") {
                UniformPaginationBar(
                    state = assessmentPagination,
                    totalItems = filteredAssessments.size,
                    itemLabel = "penilaian",
                    testTagPrefix = "home_top",
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
            items(pagedAssessments, key = { it.id }) { assessment ->
                val targetStudents = if (assessment.className.isBlank()) {
                    snapshot.students
                } else {
                    snapshot.students.filter { it.className.equals(assessment.className, ignoreCase = true) }
                }
                val graded = targetStudents.mapNotNull { st ->
                    snapshot.gradesByKey["${assessment.id}_${st.id}"]
                }
                val avg = if (graded.isNotEmpty()) graded.map { it.normalizedScore }.average() else null
                val progress = if (targetStudents.isNotEmpty()) {
                    graded.size.toFloat() / targetStudents.size.toFloat()
                } else 0f

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenAssessment(assessment) }
                        .testTag("home_assessment_card_${assessment.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    CategoryPill(assessment.categoryEnum)
                                    ScalePill(assessment.scaleTypeEnum)
                                }
                                Text(
                                    text = assessment.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (assessment.description.isNotBlank()) {
                                    Text(
                                        text = assessment.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.secondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ScoreBadge(score = avg, kkm = assessment.kkm)
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(CircleShape),
                                color = MaterialTheme.colorScheme.secondary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Text(
                                text = "${graded.size}/${targetStudents.size} dinilai",
                                style = MonoScoreSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item(key = "home_assessments_pagination_bottom") {
                UniformPaginationBar(
                    state = assessmentPagination,
                    totalItems = filteredAssessments.size,
                    itemLabel = "penilaian",
                    testTagPrefix = "home_bottom",
                    onPageChanged = {
                        scope.launch {
                            listState.animateScrollToItem(index = 4)
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }

        // Remedial spotlight
        if (remedialStudents.isNotEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Perlu Perhatian (${remedialStudents.size} di bawah KKM)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        remedialStudents.take(4).forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.student.name} (${item.student.className})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = ScoreConverter.formatScore(item.finalScore),
                                    style = MonoScoreMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.Black.copy(alpha = 0.20f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MonoScoreLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
    }
}

private fun Int.spOrDefault() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)
