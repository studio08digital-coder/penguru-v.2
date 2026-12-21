package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.GradebookRepository
import com.example.data.JournalPrefillDraft
import com.example.data.TeachingSchedule
import com.example.data.UiState
import com.example.reminder.JournalReminderScheduler
import com.example.reminder.TeacherAlarmScheduler
import com.example.ui.GradebookViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.ThemeModeToggleIconButton
import com.example.ui.screens.AlarmSettingsScreen
import com.example.ui.screens.AssessmentGradingScreen
import com.example.ui.screens.AssessmentsScreen
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.BellScheduleSettingsContent
import com.example.ui.screens.GeneralSettingsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.JournalScreen
import com.example.ui.screens.RecapScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.StudentsScreen
import com.example.ui.theme.NilaiKuTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class MainTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    HOME(R.string.nav_home, Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_home"),
    ATTENDANCE(R.string.nav_attendance, Icons.Filled.FactCheck, Icons.Outlined.FactCheck, "nav_attendance"),
    JOURNAL(R.string.nav_journal, Icons.Filled.MenuBook, Icons.Outlined.MenuBook, "nav_journal"),
    ASSESSMENTS(R.string.nav_assessments, Icons.Filled.Assignment, Icons.Outlined.Assignment, "nav_assessments"),
    SETTINGS(R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings"),
    RECAP(R.string.nav_recap, Icons.Filled.Assessment, Icons.Outlined.Assessment, "nav_recap")
}

private enum class SettingsSubTab(
    val label: String,
    val icon: ImageVector,
    val testTag: String
) {
    GENERAL("Umum", Icons.Filled.Tune, "settings_tab_general"),
    STUDENTS("Murid", Icons.Filled.Groups, "settings_tab_students"),
    BELL_SCHEDULE("Jam", Icons.Filled.Schedule, "settings_tab_bell"),
    SCHEDULE("Jadwal", Icons.Filled.CalendarMonth, "settings_tab_schedule"),
    ALARM("Alarm", Icons.Filled.Alarm, "settings_tab_alarm")
}

class MainActivity : ComponentActivity() {
    companion object {
        private const val THEME_PREFS_NAME = "nilaiku_theme_prefs"
        private const val KEY_THEME_OVERRIDE = "dark_mode_override"
        private const val THEME_DARK = "dark"
        private const val THEME_LIGHT = "light"
    }

    private var notificationPrefill by mutableStateOf<JournalPrefillDraft?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        JournalReminderScheduler.ensureNotificationChannel(this)
        TeacherAlarmScheduler.ensureAlarmNotificationChannel(this)
        handleReminderIntent(intent)
        val themePrefs = getSharedPreferences(THEME_PREFS_NAME, MODE_PRIVATE)
        val initialOverride = themePrefs.getString(KEY_THEME_OVERRIDE, null)
        setContent {
            var themeOverride by remember { mutableStateOf(initialOverride) }
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeOverride) {
                THEME_DARK -> true
                THEME_LIGHT -> false
                else -> systemDark
            }

            DisposableEffect(isDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            val toggleTheme: () -> Unit = {
                val nextMode = if (isDarkTheme) THEME_LIGHT else THEME_DARK
                themeOverride = nextMode
                themePrefs.edit().putString(KEY_THEME_OVERRIDE, nextMode).apply()
            }

            NilaiKuTheme(darkTheme = isDarkTheme) {
                AppRoot(
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = toggleTheme,
                    externalJournalPrefill = notificationPrefill,
                    onConsumeExternalPrefill = { notificationPrefill = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent)
    }

    private fun handleReminderIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(JournalReminderScheduler.EXTRA_OPEN_JOURNAL_PREFILL, false) == true) {
            val className = intent.getStringExtra(JournalReminderScheduler.EXTRA_CLASS_NAME).orEmpty()
            val lessonHour = intent.getStringExtra(JournalReminderScheduler.EXTRA_LESSON_HOUR).orEmpty()
            val subject = intent.getStringExtra(JournalReminderScheduler.EXTRA_SUBJECT).orEmpty()
            if (className.isNotBlank() && lessonHour.isNotBlank()) {
                notificationPrefill = JournalPrefillDraft(
                    dateMillis = System.currentTimeMillis(),
                    className = className,
                    lessonHour = lessonHour,
                    materialHint = subject
                )
            }
            intent.removeExtra(JournalReminderScheduler.EXTRA_OPEN_JOURNAL_PREFILL)
        }
    }
}

@Composable
private fun AppRoot(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    externalJournalPrefill: JournalPrefillDraft?,
    onConsumeExternalPrefill: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            isDarkTheme = isDarkTheme,
            onToggleTheme = onToggleTheme,
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedGradebookApp(
                currentUserId = uid,
                teacherName = user.displayName ?: "Halo, Guru",
                teacherEmail = user.email ?: "",
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                externalJournalPrefill = externalJournalPrefill,
                onConsumeExternalPrefill = onConsumeExternalPrefill
            )
        }
    }
}

@Composable
private fun AuthenticatedGradebookApp(
    currentUserId: String,
    teacherName: String,
    teacherEmail: String,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    externalJournalPrefill: JournalPrefillDraft?,
    onConsumeExternalPrefill: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: GradebookViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GradebookViewModel(GradebookRepository(db), currentUserId)
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedClass by viewModel.selectedClassFilter.collectAsStateWithLifecycle()
    val weights by viewModel.weights.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val lastCloudSyncMillis by viewModel.lastCloudSyncMillis.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var settingsSubTab by rememberSaveable { mutableStateOf(SettingsSubTab.GENERAL) }
    var activeAssessmentId by rememberSaveable { mutableStateOf<String?>(null) }
    var attendanceDateMillis by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var pendingAttendanceClassOverride by remember { mutableStateOf<String?>(null) }
    var pendingJournalPrefill by remember { mutableStateOf<JournalPrefillDraft?>(null) }

    LaunchedEffect(externalJournalPrefill) {
        if (externalJournalPrefill != null) {
            pendingJournalPrefill = externalJournalPrefill
            activeAssessmentId = null
            currentTab = MainTab.JOURNAL
            onConsumeExternalPrefill()
        }
    }

    val openJournalFromSchedule: (TeachingSchedule) -> Unit = { schedule ->
        pendingJournalPrefill = JournalPrefillDraft(
            dateMillis = System.currentTimeMillis(),
            className = schedule.className,
            lessonHour = schedule.lessonHour,
            materialHint = schedule.subject
        )
        activeAssessmentId = null
        currentTab = MainTab.JOURNAL
    }

    val navigateToSettingsSection: (SettingsSubTab) -> Unit = { section ->
        activeAssessmentId = null
        settingsSubTab = section
        currentTab = MainTab.SETTINGS
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (activeAssessmentId == null) {
                    AppTopBar(
                        currentTab = currentTab,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme
                    )
                }
            },
            bottomBar = {
                if (!useNavRail && activeAssessmentId == null) {
                    MainBottomNavigationBar(
                        currentTab = currentTab,
                        onSelectTab = { currentTab = it }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && activeAssessmentId == null) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(tab.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxSize()
                    ) {
                        if (isBusy) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        when (val state = uiState) {
                            is UiState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator()
                                        Text(
                                            text = "Memuat buku nilai...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Gagal memuat data",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            is UiState.Success -> {
                                val snapshot = state.data
                                LaunchedEffect(snapshot.schedules) {
                                    JournalReminderScheduler.syncReminders(context, snapshot.schedules)
                                }
                                LaunchedEffect(snapshot.alarms, snapshot.holidayConfig) {
                                    TeacherAlarmScheduler.syncAlarms(context, snapshot.alarms, snapshot.holidayConfig)
                                }
                                LaunchedEffect(snapshot.availableClasses, snapshot.generalSettings.allAssignedClasses) {
                                    viewModel.ensureDefaultSingleClass(
                                        availableClasses = snapshot.availableClasses,
                                        preferredClasses = snapshot.generalSettings.allAssignedClasses
                                    )
                                }
                                val recaps = remember(snapshot, selectedClass, weights) {
                                    viewModel.computeRecaps(snapshot, selectedClass, weights)
                                }
                                val activeAssessment = remember(activeAssessmentId, snapshot.assessments) {
                                    activeAssessmentId?.let { id ->
                                        snapshot.assessments.firstOrNull { it.id == id }
                                    }
                                }

                                if (activeAssessment != null) {
                                    AssessmentGradingScreen(
                                        assessment = activeAssessment,
                                        snapshot = snapshot,
                                        isDarkTheme = isDarkTheme,
                                        onToggleTheme = onToggleTheme,
                                        onBack = { activeAssessmentId = null },
                                        onSaveGrade = { studentId, raw, score, notes, exists ->
                                            viewModel.saveGrade(
                                                assessmentId = activeAssessment.id,
                                                studentId = studentId,
                                                rawValue = raw,
                                                normalizedScore = score,
                                                notes = notes,
                                                existsInStore = exists
                                            )
                                        },
                                        onSaveGradesBatch = { rows, existingIds ->
                                            viewModel.saveGradesBatch(
                                                assessmentId = activeAssessment.id,
                                                rows = rows,
                                                existingGradeIds = existingIds
                                            )
                                        },
                                        onMarkAllChecklist = { students, yes, existingIds ->
                                            viewModel.markAllChecklist(
                                                assessmentId = activeAssessment.id,
                                                students = students,
                                                yes = yes,
                                                existingGradeIds = existingIds
                                            )
                                        },
                                        onDeleteGradesBatch = { studentIds ->
                                            viewModel.deleteGradesBatch(
                                                assessmentId = activeAssessment.id,
                                                studentIds = studentIds
                                            )
                                        },
                                        onNavigateToStudents = {
                                            navigateToSettingsSection(SettingsSubTab.STUDENTS)
                                        },
                                        onShowMessage = showMessage
                                    )
                                } else {
                                    val displayTeacherName = snapshot.generalSettings.resolvedTeacherName(teacherName)
                                    when (currentTab) {
                                        MainTab.HOME -> {
                                            HomeScreen(
                                                teacherName = displayTeacherName,
                                                teacherEmail = teacherEmail,
                                                snapshot = snapshot,
                                                recaps = recaps,
                                                selectedClass = selectedClass,
                                                kkmThreshold = weights.kkmThreshold,
                                                onSelectClass = viewModel::setClassFilter,
                                                onNavigateToStudents = {
                                                    navigateToSettingsSection(SettingsSubTab.STUDENTS)
                                                },
                                                onNavigateToAssessments = { currentTab = MainTab.ASSESSMENTS },
                                                onNavigateToJournal = { currentTab = MainTab.JOURNAL },
                                                onNavigateToAttendance = { currentTab = MainTab.ATTENDANCE },
                                                onNavigateToSchedule = {
                                                    navigateToSettingsSection(SettingsSubTab.SCHEDULE)
                                                },
                                                onFillJournalFromSchedule = openJournalFromSchedule,
                                                onOpenAssessment = { activeAssessmentId = it.id },
                                                onCreateStarterPack = {
                                                    viewModel.createStarterPack(snapshot.assessments.size)
                                                },
                                                onSignOut = {
                                                    signOutUser(credentialManager, scope)
                                                }
                                            )
                                        }

                                        MainTab.ATTENDANCE -> {
                                            AttendanceScreen(
                                                snapshot = snapshot,
                                                selectedClass = selectedClass,
                                                selectedDateMillis = attendanceDateMillis,
                                                pendingClassOverride = pendingAttendanceClassOverride,
                                                onConsumeClassOverride = { pendingAttendanceClassOverride = null },
                                                onSelectDateMillis = { attendanceDateMillis = it },
                                                onSelectClass = viewModel::setClassFilter,
                                                onSaveAttendance = viewModel::saveAttendance,
                                                onMarkAllAttendance = viewModel::markAllAttendance,
                                                onDeleteAttendanceBatch = viewModel::deleteAttendanceBatch,
                                                onNavigateToStudents = {
                                                    navigateToSettingsSection(SettingsSubTab.STUDENTS)
                                                }
                                            )
                                        }

                                        MainTab.JOURNAL -> {
                                            JournalScreen(
                                                teacherName = displayTeacherName,
                                                snapshot = snapshot,
                                                selectedClass = selectedClass,
                                                onSelectClass = viewModel::setClassFilter,
                                                onCreateJournal = { dateMillis, cls, hour, mat, act, actPhotos, notes, notePhotos ->
                                                    viewModel.addJournal(
                                                        dateMillis = dateMillis,
                                                        className = cls,
                                                        lessonHour = hour,
                                                        material = mat,
                                                        activity = act,
                                                        activityPhotos = actPhotos,
                                                        notes = notes,
                                                        notesPhotos = notePhotos
                                                    )
                                                },
                                                onUpdateJournal = { journal, dateMillis, cls, hour, mat, act, actPhotos, notes, notePhotos ->
                                                    viewModel.updateJournal(
                                                        journal = journal,
                                                        dateMillis = dateMillis,
                                                        className = cls,
                                                        lessonHour = hour,
                                                        material = mat,
                                                        activity = act,
                                                        activityPhotos = actPhotos,
                                                        notes = notes,
                                                        notesPhotos = notePhotos
                                                    )
                                                },
                                                onDeleteJournal = viewModel::deleteJournal,
                                                onDeleteJournalsBatch = viewModel::deleteJournalsBatch,
                                                onOpenAttendanceForJournal = { dateMillis, cls ->
                                                    attendanceDateMillis = dateMillis
                                                    if (cls.isNotBlank()) {
                                                        pendingAttendanceClassOverride = cls
                                                        viewModel.setClassFilter(cls)
                                                    }
                                                    currentTab = MainTab.ATTENDANCE
                                                },
                                                pendingPrefill = pendingJournalPrefill,
                                                onConsumePrefill = { pendingJournalPrefill = null },
                                                onShowMessage = showMessage
                                            )
                                        }

                                        MainTab.ASSESSMENTS -> {
                                            AssessmentsScreen(
                                                snapshot = snapshot,
                                                suggestNextTitle = { cat ->
                                                    viewModel.suggestNextTitle(cat, snapshot.assessments)
                                                },
                                                onCreateAssessment = { title, desc, cat, scale, criteria, weight, kkm, cls ->
                                                    viewModel.addAssessment(
                                                        title = title,
                                                        description = desc,
                                                        category = cat,
                                                        scaleType = scale,
                                                        criteriaLabels = criteria,
                                                        weight = weight,
                                                        kkm = kkm,
                                                        className = cls,
                                                        currentCount = snapshot.assessments.size
                                                    )
                                                },
                                                onUpdateAssessment = { assessment, title, desc, cat, scale, criteria, weight, kkm, cls ->
                                                    viewModel.updateAssessment(
                                                        assessment = assessment,
                                                        title = title,
                                                        description = desc,
                                                        category = cat,
                                                        scaleType = scale,
                                                        criteriaLabels = criteria,
                                                        weight = weight,
                                                        kkm = kkm,
                                                        className = cls
                                                    )
                                                },
                                                onDeleteAssessment = { assessment ->
                                                    viewModel.deleteAssessment(assessment, snapshot)
                                                },
                                                onDeleteAssessmentsBatch = { assessmentIds ->
                                                    viewModel.deleteAssessmentsBatch(assessmentIds, snapshot)
                                                },
                                                onCreateStarterPack = {
                                                    viewModel.createStarterPack(snapshot.assessments.size)
                                                },
                                                onOpenAssessment = { activeAssessmentId = it.id }
                                            )
                                        }

                                        MainTab.SETTINGS -> {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                SettingsSubTabBar(
                                                    activeSubTab = settingsSubTab,
                                                    onSelectSubTab = { settingsSubTab = it }
                                                )
                                                when (settingsSubTab) {
                                                    SettingsSubTab.GENERAL -> {
                                                        GeneralSettingsScreen(
                                                            initialSettings = snapshot.generalSettings,
                                                            holidayConfig = snapshot.holidayConfig,
                                                            snapshot = snapshot,
                                                            accountTeacherName = teacherName,
                                                            accountEmail = teacherEmail,
                                                            lastCloudSyncMillis = lastCloudSyncMillis,
                                                            availableClasses = snapshot.allKnownClasses,
                                                            schedules = snapshot.schedules,
                                                            onSave = viewModel::saveGeneralSettings,
                                                            onSaveHolidayConfig = viewModel::saveHolidayConfig,
                                                            onForceSync = viewModel::forceSyncFromCloud,
                                                            onRestoreBackup = viewModel::restoreBackupPayload,
                                                            onShowMessage = showMessage,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }

                                                    SettingsSubTab.STUDENTS -> {
                                                        StudentsScreen(
                                                            snapshot = snapshot,
                                                            recaps = recaps,
                                                            selectedClass = selectedClass,
                                                            kkmThreshold = weights.kkmThreshold,
                                                            onSelectClass = viewModel::setClassFilter,
                                                            onAddStudent = { name, nis, className ->
                                                                viewModel.addStudent(name, nis, className, snapshot.students.size)
                                                            },
                                                            onImportStudents = { rows ->
                                                                viewModel.importStudents(rows, snapshot.students.size)
                                                            },
                                                            onUpdateStudent = { student, name, nis, className ->
                                                                viewModel.updateStudent(student, name, nis, className)
                                                            },
                                                            onDeleteStudent = { student ->
                                                                viewModel.deleteStudent(student, snapshot)
                                                            },
                                                            onDeleteStudentsBatch = { studentIds ->
                                                                viewModel.deleteStudentsBatch(studentIds, snapshot)
                                                            },
                                                            onShowMessage = showMessage,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }

                                                    SettingsSubTab.BELL_SCHEDULE -> {
                                                        BellScheduleSettingsContent(
                                                            initialConfig = snapshot.bellSchedule,
                                                            onSave = viewModel::saveBellSchedule,
                                                            onShowMessage = showMessage,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }

                                                    SettingsSubTab.SCHEDULE -> {
                                                        ScheduleScreen(
                                                            snapshot = snapshot,
                                                            selectedClass = selectedClass,
                                                            onSelectClass = viewModel::setClassFilter,
                                                            onCreateSchedule = viewModel::addSchedule,
                                                            onUpdateSchedule = viewModel::updateSchedule,
                                                            onSaveBellSchedule = viewModel::saveBellSchedule,
                                                            onToggleReminder = viewModel::toggleScheduleReminder,
                                                            onDeleteSchedule = viewModel::deleteSchedule,
                                                            onDeleteSchedulesBatch = viewModel::deleteSchedulesBatch,
                                                            onFillJournalFromSchedule = openJournalFromSchedule,
                                                            onShowMessage = showMessage,
                                                            onNavigateToBellSettings = {
                                                                settingsSubTab = SettingsSubTab.BELL_SCHEDULE
                                                            },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }

                                                    SettingsSubTab.ALARM -> {
                                                        AlarmSettingsScreen(
                                                            alarms = snapshot.alarms,
                                                            holidayConfig = snapshot.holidayConfig,
                                                            onAddAlarm = viewModel::addAlarm,
                                                            onUpdateAlarm = viewModel::updateAlarm,
                                                            onToggleAlarmEnabled = viewModel::toggleAlarmEnabled,
                                                            onDeleteAlarm = viewModel::deleteAlarm,
                                                            onCreateStarterAlarms = viewModel::createStarterAlarms,
                                                            onShowMessage = showMessage,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        MainTab.RECAP -> {
                                            RecapScreen(
                                                snapshot = snapshot,
                                                recaps = recaps,
                                                selectedClass = selectedClass,
                                                weights = weights,
                                                onSelectClass = viewModel::setClassFilter,
                                                onUpdateWeights = viewModel::updateWeights,
                                                onShowMessage = showMessage
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppTopBar(
    currentTab: MainTab,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(48.dp)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(currentTab.labelRes),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ThemeModeToggleIconButton(
                    isDarkTheme = isDarkTheme,
                    onToggle = onToggleTheme,
                    testTag = "theme_mode_toggle_button"
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun MainBottomNavigationBar(
    currentTab: MainTab,
    onSelectTab: (MainTab) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    val labelText = stringResource(tab.labelRes)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Tab) { onSelectTab(tab) }
                            .padding(vertical = 4.dp, horizontal = 2.dp)
                            .testTag(tab.tag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                            modifier = Modifier
                                .width(44.dp)
                                .height(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = labelText,
                                    tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 12.sp
                            ),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubTabBar(
    activeSubTab: SettingsSubTab,
    onSelectSubTab: (SettingsSubTab) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SettingsSubTab.entries.forEach { tab ->
                val isSelected = activeSubTab == tab
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) { onSelectSubTab(tab) }
                        .testTag(tab.testTag)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 3.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                lineHeight = 12.sp
                            ),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
