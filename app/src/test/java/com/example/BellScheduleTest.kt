package com.example

import com.example.data.BellScheduleConfig
import com.example.data.BreakTimeSlot
import com.example.data.PeriodTimeSlot
import org.junit.Assert.assertEquals
import org.junit.Test

class BellScheduleTest {

    @Test
    fun generateAutoPeriods_respectsIstirahat1AndIstirahat2InOrder() {
        val breaks = listOf(
            BreakTimeSlot("Istirahat 1", afterPeriod = 3, startHour = 9, startMinute = 15, endHour = 9, endMinute = 30),
            BreakTimeSlot("Istirahat 2", afterPeriod = 6, startHour = 11, startMinute = 45, endHour = 12, endMinute = 15)
        )

        val (periods, updatedBreaks) = BellScheduleConfig.generateAutoPeriods(
            firstStartHour = 7,
            firstStartMinute = 0,
            durationMinutes = 45,
            totalPeriods = 11,
            breaks = breaks
        )

        assertEquals(11, periods.size)
        assertEquals(2, updatedBreaks.size)

        // Jam ke-1..3: 07:00-07:45, 07:45-08:30, 08:30-09:15
        assertEquals("07:00 – 07:45", periods[0].formattedRange)
        assertEquals("07:45 – 08:30", periods[1].formattedRange)
        assertEquals("08:30 – 09:15", periods[2].formattedRange)

        // Istirahat 1 (15 mnt): 09:15-09:30
        assertEquals("Istirahat 1", updatedBreaks[0].label)
        assertEquals("09:15 – 09:30", updatedBreaks[0].formattedRange)
        assertEquals(15, updatedBreaks[0].durationMinutes)

        // Jam ke-4..6: 09:30-10:15, 10:15-11:00, 11:00-11:45
        assertEquals("09:30 – 10:15", periods[3].formattedRange)
        assertEquals("10:15 – 11:00", periods[4].formattedRange)
        assertEquals("11:00 – 11:45", periods[5].formattedRange)

        // Istirahat 2 (30 mnt): 11:45-12:15
        assertEquals("Istirahat 2", updatedBreaks[1].label)
        assertEquals("11:45 – 12:15", updatedBreaks[1].formattedRange)
        assertEquals(30, updatedBreaks[1].durationMinutes)

        // Jam ke-7..11: 12:15-13:00 .. 15:15-16:00
        assertEquals("12:15 – 13:00", periods[6].formattedRange)
        assertEquals("15:15 – 16:00", periods[10].formattedRange)
    }

    @Test
    fun generateAutoPeriods_customDurationAndReversedBreakOrderPreservesIndices() {
        // User put Istirahat 1 after Jam ke-6 (20 mnt) and Istirahat 2 after Jam ke-3 (15 mnt)
        val breaks = listOf(
            BreakTimeSlot("Istirahat 1", afterPeriod = 6, startHour = 11, startMinute = 0, endHour = 11, endMinute = 20),
            BreakTimeSlot("Istirahat 2", afterPeriod = 3, startHour = 9, startMinute = 0, endHour = 9, endMinute = 15)
        )

        val (periods, updatedBreaks) = BellScheduleConfig.generateAutoPeriods(
            firstStartHour = 7,
            firstStartMinute = 30,
            durationMinutes = 40,
            totalPeriods = 8,
            breaks = breaks
        )

        // Jam 1: 07:30-08:10, Jam 2: 08:10-08:50, Jam 3: 08:50-09:30
        assertEquals("08:50 – 09:30", periods[2].formattedRange)
        // Index 1 (Istirahat 2, after Jam 3, 15 mnt) -> 09:30-09:45
        assertEquals("Istirahat 2", updatedBreaks[1].label)
        assertEquals("09:30 – 09:45", updatedBreaks[1].formattedRange)
        // Jam 4: 09:45-10:25, Jam 5: 10:25-11:05, Jam 6: 11:05-11:45
        assertEquals("09:45 – 10:25", periods[3].formattedRange)
        assertEquals("11:05 – 11:45", periods[5].formattedRange)
        // Index 0 (Istirahat 1, after Jam 6, 20 mnt) -> 11:45-12:05
        assertEquals("Istirahat 1", updatedBreaks[0].label)
        assertEquals("11:45 – 12:05", updatedBreaks[0].formattedRange)
        // Jam 7: 12:05-12:45
        assertEquals("12:05 – 12:45", periods[6].formattedRange)
    }

    @Test
    fun generateAutoPeriods_breakAfterPeriodZeroAdvancesPeriodOneStart() {
        val zero = PeriodTimeSlot(0, 6, 45, 7, 0)
        val breaks = listOf(
            BreakTimeSlot("Istirahat 1", afterPeriod = 0, startHour = 7, startMinute = 0, endHour = 7, endMinute = 15),
            BreakTimeSlot("Istirahat 2", afterPeriod = 4, startHour = 10, startMinute = 0, endHour = 10, endMinute = 30)
        )

        val (periods, updatedBreaks) = BellScheduleConfig.generateAutoPeriods(
            firstStartHour = 7,
            firstStartMinute = 0,
            durationMinutes = 40,
            totalPeriods = 6,
            breaks = breaks,
            periodZero = zero
        )

        // Istirahat 1 right after Jam ke-0 (07:00-07:15) pushes Jam ke-1 to start at 07:15
        assertEquals("07:00 – 07:15", updatedBreaks[0].formattedRange)
        assertEquals("07:15 – 07:55", periods[0].formattedRange)
        // Jam 4 ends at 07:15 + 160 = 09:55 -> Istirahat 2 (30 mnt) = 09:55-10:25
        assertEquals("09:55 – 10:25", updatedBreaks[1].formattedRange)
        assertEquals("10:25 – 11:05", periods[4].formattedRange)
    }

    @Test
    fun perDayBellSchedule_mondayApelAndFridaySholatJumatPresetsWorkAndRoundTrip() {
        val monday = com.example.data.DayBellSchedule.mondayApelPreset()
        val friday = com.example.data.DayBellSchedule.fridaySholatJumatPreset()

        // Monday: Jam ke-0 Apel 07:00-07:45 pushes Jam ke-1 to 07:45
        assertEquals(true, monday.includePeriodZero)
        assertEquals("07:00 – 07:45", monday.periodSlot(0)?.formattedRange)
        assertEquals("07:45 – 08:30", monday.periodSlot(1)?.formattedRange)

        // Friday: Max Jam ke-9 (no Jam ke-0), 40 mnt/jam, Istirahat 2 Sholat Jumat 90 minutes (11:15 - 12:45)
        assertEquals(9, friday.safeMaxPeriods)
        assertEquals(9, friday.activePeriods.size)
        assertEquals(true, friday.activePeriods.none { it.periodNumber == 10 })
        val sholatBreak = friday.activeBreaks.first { it.label.contains("Jum", ignoreCase = true) }
        assertEquals(90, sholatBreak.durationMinutes)
        assertEquals("11:15 – 12:45", sholatBreak.formattedRange)
        assertEquals("12:45 – 13:25", friday.periodSlot(7)?.formattedRange)

        // Round-trip serialization to/from Firestore storage strings
        val config = BellScheduleConfig(
            maxPeriods = 11,
            includePeriodZero = false,
            periods = BellScheduleConfig.defaultPeriods(),
            breaks = BellScheduleConfig.defaultBreaks(),
            dayOverrides = mapOf(1 to monday, 5 to friday),
            isCustomized = true
        )
        val storedList = config.toDayOverridesStorageList()
        assertEquals(2, storedList.size)

        val parsed = storedList.mapNotNull { com.example.data.DayBellSchedule.fromDayOverrideStorageString(it) }.toMap()
        val restored = config.copy(dayOverrides = parsed)

        // Senin uses custom Apel schedule; Selasa falls back to standard; Jumat uses max 9 + 90-min break
        assertEquals(true, restored.hasCustomDay(1))
        assertEquals(false, restored.hasCustomDay(2))
        assertEquals(true, restored.hasCustomDay(5))

        assertEquals("07:45 – 08:30", restored.forDay(1).periodSlot(1)?.formattedRange)
        assertEquals("07:00 – 07:45", restored.forDay(2).periodSlot(1)?.formattedRange)
        assertEquals(9, restored.forDay(5).safeMaxPeriods)
        assertEquals("12:45 – 13:25", restored.forDay(5).periodSlot(7)?.formattedRange)
    }

    @Test
    fun generalSettings_multiSubjectPerClassLookupAndRoundTrip() {
        val fisika = com.example.data.SubjectAssignment("Fisika", listOf("X IPA 1", "X IPA 2"))
        val matematika = com.example.data.SubjectAssignment("Matematika", listOf("X IPA 1", "XI IPA 1"))

        val stored = listOf(fisika.toStorageString(), matematika.toStorageString())
        val parsed = stored.mapNotNull { com.example.data.SubjectAssignment.fromStorageString(it) }
        val settings = com.example.data.GeneralSettings(subjectAssignments = parsed, isSaved = true)

        // X IPA 1 has 2 subjects -> dropdown options [Fisika, Matematika]
        assertEquals(listOf("Fisika", "Matematika"), settings.subjectsForClass("X IPA 1"))
        assertEquals(listOf("Fisika", "Matematika"), settings.subjectsForClass("x ipa 1"))
        // X IPA 2 has 1 subject -> auto-fill [Fisika]
        assertEquals(listOf("Fisika"), settings.subjectsForClass("X IPA 2"))
        // XI IPA 1 has 1 subject -> auto-fill [Matematika]
        assertEquals(listOf("Matematika"), settings.subjectsForClass("XI IPA 1"))
        // Unassigned class -> empty
        assertEquals(emptyList<String>(), settings.subjectsForClass("XII IPS 1"))
        // Summaries
        assertEquals("Fisika, Matematika", settings.displaySubjectsSummary)
        assertEquals("X IPA 1, X IPA 2, XI IPA 1", settings.displayClassesSummary)
    }

    @Test
    fun gradebookSnapshot_syncsByDayAndWarnsOnUntaughtOrUnscheduledClass() {
        // Tuesday (Selasa): 2026-12-22
        val tuesdayMillis = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 22, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        // Wednesday (Rabu): 2026-12-23
        val wednesdayMillis = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 23, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        val settings = com.example.data.GeneralSettings(
            subjectAssignments = listOf(
                com.example.data.SubjectAssignment("Fisika", listOf("X IPA 1", "X IPA 2"))
            ),
            isSaved = true
        )
        val tuesdaySlot1 = com.example.data.TeachingSchedule(
            id = "s1",
            dayOfWeek = com.example.data.ScheduleDay.SELASA.isoDay,
            className = "X IPA 1",
            startPeriod = 1,
            endPeriod = 2,
            lessonHour = "1–2",
            subject = "Fisika"
        )
        val tuesdaySlot2 = com.example.data.TeachingSchedule(
            id = "s2",
            dayOfWeek = com.example.data.ScheduleDay.SELASA.isoDay,
            className = "X IPA 2",
            startPeriod = 5,
            endPeriod = 6,
            lessonHour = "5–6",
            subject = "Fisika"
        )
        val snapshot = com.example.ui.GradebookSnapshot(
            students = emptyList(),
            assessments = emptyList(),
            grades = emptyList(),
            journals = emptyList(),
            attendance = emptyList(),
            schedules = listOf(tuesdaySlot2, tuesdaySlot1), // unsorted intentionally
            generalSettings = settings
        )

        // Tuesday slots sorted by startPeriod
        val selasaSlots = snapshot.schedulesForDate(tuesdayMillis)
        assertEquals(listOf("X IPA 1", "X IPA 2"), selasaSlots.map { it.className })
        assertEquals(listOf("1–2", "5–6"), selasaSlots.map { it.formattedPeriodLabel })
        assertEquals(listOf("X IPA 1", "X IPA 2"), snapshot.scheduledClassesForDate(tuesdayMillis))

        // Valid class on Tuesday -> no warning
        assertEquals(null, snapshot.classWarningForDate("X IPA 1", tuesdayMillis))
        assertEquals(null, snapshot.untaughtClassWarningForSchedule("X IPA 2"))

        // Taught class (X IPA 1) on Wednesday (no schedule on Rabu) -> unscheduled warning
        val wedWarning = snapshot.classWarningForDate("X IPA 1", wednesdayMillis)
        assertEquals(true, wedWarning != null && wedWarning.contains("Rabu"))

        // Untaught class (XI IPS 3) -> untaught warning for both schedule & date
        val untaughtDateWarning = snapshot.classWarningForDate("XI IPS 3", tuesdayMillis)
        val untaughtSchedWarning = snapshot.untaughtClassWarningForSchedule("XI IPS 3")
        assertEquals(true, untaughtDateWarning != null && untaughtDateWarning.contains("XI IPS 3"))
        assertEquals(true, untaughtSchedWarning != null && untaughtSchedWarning.contains("XI IPS 3"))
    }
}
