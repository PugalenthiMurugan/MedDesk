package com.example

import com.example.data.backup.BackupSerializer
import com.example.data.backup.BackupZipHelper
import com.example.data.backup.ContactBackup
import com.example.data.backup.DepartmentBackup
import com.example.data.backup.DiaryBackupPayload
import com.example.data.backup.FollowUpNoteBackup
import com.example.data.backup.QuickNoteBackup
import com.example.data.backup.SubtaskBackup
import com.example.data.backup.TaskBackup
import com.example.data.local.ContactEntity
import com.example.data.local.DepartmentEntity
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.QuickNoteEntity
import com.example.data.local.RoomMigrations
import com.example.data.local.SubtaskEntity
import com.example.data.local.TaskEntity
import com.example.data.model.AppFontScale
import com.example.data.model.TaskOwnership
import com.example.data.model.TaskPriority
import com.example.data.model.TaskRecurrence
import com.example.data.model.TaskStatus
import com.example.data.model.Workspace
import com.example.data.preferences.QuietHoursConfig
import com.example.data.preferences.UserProfile
import com.example.data.sync.SyncKeyUtils
import com.example.notifications.MorningBriefingFormatter
import com.example.notifications.QuietHoursEvaluator
import com.example.notifications.ReminderScheduler
import com.example.ui.theme.AccentColorPalette
import com.example.updater.AppUpdater
import com.example.util.CommunicationUtils
import com.example.util.DateTimeUtils
import com.example.util.EmbeddedThumbnail
import com.example.util.ExcelExporter
import com.example.util.HandoverReportGenerator
import com.example.util.PhotoAttachment
import com.example.util.PhotoAttachmentUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ExampleUnitTest {

    @Test
    fun backupSerializer_roundTripPreservesWorkspaceCountersQuietHoursAndBackwardCompatibility() {
        val serializer = BackupSerializer()
        val payload = DiaryBackupPayload(
            schemaVersion = 3,
            exportedAtMillis = 1_700_000_000_000L,
            preReminderMinutes = 60,
            defaultCountryCode = "+44",
            hospitalTicketCounter = 112,
            personalTicketCounter = 104,
            quietHoursEnabled = true,
            quietHoursStartMinute = 20 * 60,
            quietHoursEndMinute = 7 * 60,
            quietHoursOffDays = listOf(Calendar.SUNDAY, Calendar.SATURDAY),
            quietHoursAllowUrgent = true,
            departments = listOf(
                DepartmentBackup("ICU", isDefault = true, sortOrder = 0, workspace = Workspace.HOSPITAL.name),
                DepartmentBackup("Home", isDefault = true, sortOrder = 0, workspace = Workspace.PERSONAL.name)
            ),
            contacts = listOf(
                ContactBackup(
                    id = 1L,
                    name = "Ramesh Nair",
                    roleOrDepartment = "Biomedical Lead",
                    phone = "+919845012345",
                    email = "ramesh.nair@hospitalops.org",
                    createdAtMillis = 1_700_000_000_000L,
                    workspace = Workspace.HOSPITAL.name
                ),
                ContactBackup(
                    id = 2L,
                    name = "Ananya Home",
                    roleOrDepartment = "Family",
                    phone = "+919800000001",
                    email = "ananya@family.org",
                    createdAtMillis = 1_700_000_000_000L,
                    workspace = Workspace.PERSONAL.name
                )
            ),
            tasks = listOf(
                TaskBackup(
                    id = 1L,
                    ticketId = "MED-101",
                    title = "Calibrate ICU Ventilator Backup Units",
                    notes = "Bay 3 and 4 check",
                    ownership = TaskOwnership.ASSIGNED.name,
                    department = "Biomedical",
                    priority = TaskPriority.URGENT.name,
                    status = TaskStatus.IN_PROGRESS.name,
                    dueAtMillis = 1_700_010_000_000L,
                    assigneeContactId = 1L,
                    assigneeName = "Ramesh Nair",
                    assigneePhone = "+919845012345",
                    assigneeEmail = "ramesh.nair@hospitalops.org",
                    reminderEnabled = true,
                    recurrence = TaskRecurrence.WEEKLY.name,
                    photoPaths = "/data/user/0/com.example/files/task_photos/p1.jpg",
                    createdAtMillis = 1_700_000_000_000L,
                    updatedAtMillis = 1_700_000_000_000L,
                    completedAtMillis = null,
                    workspace = Workspace.HOSPITAL.name
                ),
                TaskBackup(
                    id = 2L,
                    ticketId = "PER-101",
                    title = "Pay Electricity Bill",
                    notes = "Monthly bill",
                    ownership = TaskOwnership.MY_TASK.name,
                    department = "Bills & EMIs",
                    priority = TaskPriority.HIGH.name,
                    status = TaskStatus.TO_DO.name,
                    dueAtMillis = 1_700_020_000_000L,
                    assigneeContactId = null,
                    assigneeName = "",
                    assigneePhone = "",
                    assigneeEmail = "",
                    reminderEnabled = true,
                    createdAtMillis = 1_700_000_000_000L,
                    updatedAtMillis = 1_700_000_000_000L,
                    completedAtMillis = null,
                    workspace = Workspace.PERSONAL.name
                )
            ),
            followUpNotes = listOf(
                FollowUpNoteBackup(
                    id = 1L,
                    taskId = 1L,
                    note = "Flow check complete",
                    createdAtMillis = 1_700_000_500_000L
                )
            )
        )

        val json = serializer.toJson(payload)
        val decoded = serializer.fromJson(json)
        assertNotNull(decoded)
        assertEquals(60, decoded?.preReminderMinutes)
        assertEquals("+44", decoded?.defaultCountryCode)
        assertEquals(112, decoded?.hospitalTicketCounter)
        assertEquals(104, decoded?.personalTicketCounter)
        assertTrue(decoded?.quietHoursEnabled == true)
        assertEquals(listOf(Calendar.SUNDAY, Calendar.SATURDAY), decoded?.quietHoursOffDays)
        assertEquals(2, decoded?.departments?.size)
        assertEquals(Workspace.HOSPITAL.name, decoded?.tasks?.get(0)?.workspace)
        assertEquals(Workspace.PERSONAL.name, decoded?.tasks?.get(1)?.workspace)
        assertEquals("PER-101", decoded?.tasks?.get(1)?.ticketId)

        // Verify legacy v1/v2 backup JSON missing "workspace" defaults safely to HOSPITAL
        val legacyJson = """
            {
              "schemaVersion": 2,
              "exportedAtMillis": 1700000000000,
              "preReminderMinutes": 30,
              "defaultCountryCode": "+91",
              "departments": [{"name": "ICU", "isDefault": true, "sortOrder": 0}],
              "contacts": [{"id": 1, "name": "Legacy Contact", "roleOrDepartment": "OPD", "phone": "+919845000000", "email": "a@b.com", "createdAtMillis": 1700000000000}],
              "tasks": [{"id": 1, "ticketId": "ADM-101", "title": "Legacy Task", "notes": "", "ownership": "MY_TASK", "department": "ICU", "priority": "NORMAL", "status": "TO_DO", "dueAtMillis": null, "assigneeContactId": null, "assigneeName": "", "assigneePhone": "", "assigneeEmail": "", "reminderEnabled": false, "createdAtMillis": 1700000000000, "updatedAtMillis": 1700000000000, "completedAtMillis": null}],
              "followUpNotes": []
            }
        """.trimIndent()
        val legacyDecoded = serializer.fromJson(legacyJson)
        assertNotNull(legacyDecoded)
        assertEquals("HOSPITAL", legacyDecoded?.departments?.firstOrNull()?.workspace)
        assertEquals("HOSPITAL", legacyDecoded?.contacts?.firstOrNull()?.workspace)
        assertEquals("HOSPITAL", legacyDecoded?.tasks?.firstOrNull()?.workspace)
    }

    @Test
    fun dateTimeUtils_overdueAndDoneLogicWorksAccurately() {
        val now = 1_700_000_000_000L
        val overdueTask = sampleTask(
            ticketId = "ADM-101",
            status = TaskStatus.IN_PROGRESS,
            dueAtMillis = now - 60_000L
        )
        val futureTask = sampleTask(
            ticketId = "ADM-102",
            status = TaskStatus.TO_DO,
            dueAtMillis = now + 3_600_000L
        )
        val completedPastTask = sampleTask(
            ticketId = "ADM-103",
            status = TaskStatus.DONE,
            dueAtMillis = now - 60_000L,
            completedAtMillis = now
        )

        assertTrue(DateTimeUtils.isOverdue(overdueTask, now))
        assertFalse(DateTimeUtils.isOverdue(futureTask, now))
        assertFalse(DateTimeUtils.isOverdue(completedPastTask, now))
        assertTrue(DateTimeUtils.isCompletedToday(completedPastTask, now))
    }

    @Test
    fun dateTimeUtils_formatOverdueAgingCoversDaysHoursMinutesAndNull() {
        val now = 1_700_000_000_000L
        val twoDaysOverdue = sampleTask("ADM-201", TaskStatus.PENDING, now - (2L * 24 * 60 * 60_000L))
        val threeHoursOverdue = sampleTask("ADM-202", TaskStatus.TO_DO, now - (3L * 60 * 60_000L))
        val tenMinsOverdue = sampleTask("ADM-203", TaskStatus.IN_PROGRESS, now - (10L * 60_000L))
        val futureTask = sampleTask("ADM-204", TaskStatus.TO_DO, now + 60_000L)

        assertEquals("Overdue by 2 days", DateTimeUtils.formatOverdueAging(twoDaysOverdue, now))
        assertEquals("Overdue by 3 hours", DateTimeUtils.formatOverdueAging(threeHoursOverdue, now))
        assertEquals("Overdue by 10 min", DateTimeUtils.formatOverdueAging(tenMinsOverdue, now))
        assertNull(DateTimeUtils.formatOverdueAging(futureTask, now))
    }

    @Test
    fun dateTimeUtils_computeNextDueMillisAdvancesDailyWeeklyMonthly() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 10, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val base = cal.timeInMillis

        val nextDaily = Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.computeNextDueMillis(base, TaskRecurrence.DAILY, nowMillis = base)
        }
        assertEquals(11, nextDaily.get(Calendar.DAY_OF_MONTH))

        val nextWeekly = Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.computeNextDueMillis(base, TaskRecurrence.WEEKLY, nowMillis = base)
        }
        assertEquals(17, nextWeekly.get(Calendar.DAY_OF_MONTH))

        val nextMonthly = Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.computeNextDueMillis(base, TaskRecurrence.MONTHLY, nowMillis = base)
        }
        assertEquals(Calendar.APRIL, nextMonthly.get(Calendar.MONTH))
        assertEquals(10, nextMonthly.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun communicationUtils_whatsAppCountryCodeNormalizationWorks() {
        assertEquals("919845012345", CommunicationUtils.formatPhoneForWhatsApp("9845012345", "+91"))
        assertEquals("919845012345", CommunicationUtils.formatPhoneForWhatsApp("09845012345", "+91"))
        assertEquals("919845012345", CommunicationUtils.formatPhoneForWhatsApp("+91 98450-12345", "+1"))
        assertEquals("15551234567", CommunicationUtils.formatPhoneForWhatsApp("5551234567", "+1"))
    }

    @Test
    fun communicationUtils_buildsFormattedSubjectEscalationAndPendingList() {
        val now = 1_700_000_000_000L
        val openTask = sampleTask(
            ticketId = "ADM-101",
            status = TaskStatus.PENDING,
            dueAtMillis = now - (2L * 24 * 60 * 60_000L)
        )
        val doneTask = sampleTask(
            ticketId = "ADM-102",
            status = TaskStatus.DONE,
            dueAtMillis = now + 10_000L
        )

        assertEquals("[Reminder ADM-101] Oxygen Manifold Check", CommunicationUtils.buildEmailSubject(openTask))
        val compiled = CommunicationUtils.buildPendingListMessage(listOf(openTask, doneTask), "Biomedical")
        assertTrue(compiled.contains("MedDesk"))
        assertTrue(compiled.contains("ADM-101"))
        assertFalse(compiled.contains("ADM-102"))

        val escalationSubject = CommunicationUtils.buildEscalationEmailSubject(openTask, now)
        val escalationBody = CommunicationUtils.buildEscalationMessage(openTask, now)
        assertTrue(escalationSubject.contains("ESCALATION"))
        assertTrue(escalationSubject.contains("Overdue by 2 days"))
        assertTrue(escalationBody.contains("URGENT ESCALATION"))
        assertTrue(escalationBody.contains("ADM-101"))
    }

    @Test
    fun handoverReportGenerator_strictlyExcludesPersonalWorkspaceTasks() {
        val now = 1_700_000_000_000L
        val hospDone = sampleTask("MED-301", TaskStatus.DONE, now - 3600_000L, completedAtMillis = now)
        val hospInProg = sampleTask("MED-302", TaskStatus.IN_PROGRESS, now + 3600_000L)
        val hospPending = sampleTask("MED-303", TaskStatus.PENDING, now - 7200_000L)
        val personalDue = sampleTask(
            ticketId = "PER-901",
            status = TaskStatus.PENDING,
            dueAtMillis = now - 7200_000L,
            workspace = Workspace.PERSONAL
        ).copy(title = "Buy Groceries & Pay EMI")

        val snapshot = HandoverReportGenerator.buildSnapshot(
            listOf(hospDone, hospInProg, hospPending, personalDue),
            nowMillis = now
        )
        assertEquals(1, snapshot.completedToday.size)
        assertEquals(1, snapshot.inProgress.size)
        assertEquals(1, snapshot.pendingOrToDo.size)

        val summary = HandoverReportGenerator.buildHandoverTextSummary(
            listOf(hospDone, hospInProg, hospPending, personalDue),
            nowMillis = now
        )
        assertTrue(summary.contains("MED-301"))
        assertTrue(summary.contains("MED-302"))
        assertTrue(summary.contains("MED-303"))
        assertFalse(summary.contains("PER-901"))
        assertFalse(summary.contains("Buy Groceries"))
    }

    @Test
    fun workspaceEnum_parsesPrefixesAndFallbackSafely() {
        assertEquals(Workspace.HOSPITAL, Workspace.fromString(null))
        assertEquals(Workspace.HOSPITAL, Workspace.fromString("UNKNOWN"))
        assertEquals(Workspace.PERSONAL, Workspace.fromString("personal"))
        assertEquals("MED", Workspace.HOSPITAL.ticketPrefix)
        assertEquals("PER", Workspace.PERSONAL.ticketPrefix)
    }

    @Test
    fun quietHoursEvaluator_respectsPersonalAlwaysOnOvernightOffDaysAndUrgentBypass() {
        val config = QuietHoursConfig(
            enabled = true,
            startMinute = 20 * 60, // 8:00 PM
            endMinute = 7 * 60,    // 7:00 AM
            offDays = setOf(Calendar.SUNDAY),
            allowUrgent = true
        )

        // Monday 10:30 PM -> inside overnight quiet hours
        val mondayNight = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 9, 22, 30, 0) // March 9, 2026 is Monday
        }.timeInMillis

        // Monday 2:00 PM -> inside work hours
        val mondayAfternoon = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 9, 14, 0, 0)
        }.timeInMillis

        // Sunday 11:00 AM -> full off-day
        val sundayMorning = Calendar.getInstance().apply {
            set(2026, Calendar.MARCH, 8, 11, 0, 0) // March 8, 2026 is Sunday
        }.timeInMillis

        // Personal reminders NEVER silenced, even Sunday or late night
        assertFalse(QuietHoursEvaluator.shouldSilenceReminder(config, Workspace.PERSONAL, TaskPriority.NORMAL, mondayNight))
        assertFalse(QuietHoursEvaluator.shouldSilenceReminder(config, Workspace.PERSONAL, TaskPriority.HIGH, sundayMorning))

        // Hospital non-urgent silenced at night and on Sunday off-day
        assertTrue(QuietHoursEvaluator.shouldSilenceReminder(config, Workspace.HOSPITAL, TaskPriority.HIGH, mondayNight))
        assertTrue(QuietHoursEvaluator.shouldSilenceReminder(config, Workspace.HOSPITAL, TaskPriority.NORMAL, sundayMorning))

        // Hospital non-urgent delivers normally during Monday work hours
        assertFalse(QuietHoursEvaluator.shouldSilenceReminder(config, Workspace.HOSPITAL, TaskPriority.NORMAL, mondayAfternoon))

        // Urgent Hospital delivers when allowUrgent = true, silenced when allowUrgent = false
        assertFalse(QuietHoursEvaluator.shouldSilenceReminder(config, Workspace.HOSPITAL, TaskPriority.URGENT, mondayNight))
        assertTrue(
            QuietHoursEvaluator.shouldSilenceReminder(
                config.copy(allowUrgent = false),
                Workspace.HOSPITAL,
                TaskPriority.URGENT,
                mondayNight
            )
        )

        // Disabled config never silences
        assertFalse(
            QuietHoursEvaluator.shouldSilenceReminder(
                config.copy(enabled = false),
                Workspace.HOSPITAL,
                TaskPriority.NORMAL,
                sundayMorning
            )
        )
    }

    @Test
    fun roomMigrations_registryIncludesAllMigrationsThroughV6() {
        assertEquals(5, RoomMigrations.registeredMigrationCount())
        assertEquals(1, RoomMigrations.MIGRATION_1_2.startVersion)
        assertEquals(2, RoomMigrations.MIGRATION_1_2.endVersion)
        assertEquals(2, RoomMigrations.MIGRATION_2_3.startVersion)
        assertEquals(3, RoomMigrations.MIGRATION_2_3.endVersion)
        assertEquals(3, RoomMigrations.MIGRATION_3_4.startVersion)
        assertEquals(4, RoomMigrations.MIGRATION_3_4.endVersion)
        assertEquals(4, RoomMigrations.MIGRATION_4_5.startVersion)
        assertEquals(5, RoomMigrations.MIGRATION_4_5.endVersion)
        assertEquals(5, RoomMigrations.MIGRATION_5_6.startVersion)
        assertEquals(6, RoomMigrations.MIGRATION_5_6.endVersion)
    }

    @Test
    fun accentColorPalette_swatchesHexParsingAndContrastTokensWork() {
        assertTrue(AccentColorPalette.swatches.size >= 8)
        assertEquals(0xFF0F766EL, AccentColorPalette.parseHexColorArgb("#0F766E"))
        assertEquals(0xFF4F46E5L, AccentColorPalette.parseHexColorArgb("4f46e5"))
        assertNull(AccentColorPalette.parseHexColorArgb("XYZ123"))
        assertEquals("#0F766E", AccentColorPalette.formatHexRgb(0xFF0F766EL))

        // Dark indigo background gets white foreground; very bright yellow gets dark slate foreground
        assertEquals(0xFFFFFFFFL, AccentColorPalette.contrastForeground(0xFF0F766EL))
        assertEquals(0xFF0F172AL, AccentColorPalette.contrastForeground(0xFFFEF08AL))

        val lightTokens = AccentColorPalette.deriveTokens(0xFFE11D48L, isDark = false)
        assertEquals(0xFFE11D48L, lightTokens.primaryArgb)
        assertEquals(0xFFFFFFFFL, lightTokens.onPrimaryArgb)
    }

    @Test
    fun backupSerializer_v4PreservesSubtasksQuickNotesBrandingAndBriefing() {
        val serializer = BackupSerializer()
        val payload = DiaryBackupPayload(
            schemaVersion = 4,
            exportedAtMillis = 1_700_000_000_000L,
            preReminderMinutes = 30,
            personalWorkspaceName = "HomeDesk",
            hospitalAccentColorArgb = 0xFF1D4ED8L,
            personalAccentColorArgb = 0xFF059669L,
            themePreference = "DARK",
            useDynamicWallpaperColors = true,
            morningBriefingEnabled = true,
            morningBriefingMinute = 7 * 60 + 30,
            departments = emptyList(),
            contacts = emptyList(),
            tasks = emptyList(),
            followUpNotes = emptyList(),
            subtasks = listOf(
                SubtaskBackup(id = 10L, taskId = 1L, title = "Check oxygen gauge", isCompleted = true, sortOrder = 0)
            ),
            quickNotes = listOf(
                QuickNoteBackup(
                    id = 20L,
                    workspace = Workspace.PERSONAL.name,
                    title = "Groceries",
                    content = "Milk and bread",
                    isPinned = true,
                    createdAt = 1_700_000_000_000L,
                    updatedAt = 1_700_000_050_000L
                )
            )
        )

        val decoded = serializer.fromJson(serializer.toJson(payload))
        assertNotNull(decoded)
        assertEquals("HomeDesk", decoded?.personalWorkspaceName)
        assertEquals(0xFF1D4ED8L, decoded?.hospitalAccentColorArgb)
        assertEquals(0xFF059669L, decoded?.personalAccentColorArgb)
        assertTrue(decoded?.morningBriefingEnabled == true)
        assertEquals(7 * 60 + 30, decoded?.morningBriefingMinute)
        assertEquals(1, decoded?.subtasks?.size)
        assertTrue(decoded?.subtasks?.firstOrNull()?.isCompleted == true)
        assertEquals(1, decoded?.quickNotes?.size)
        assertTrue(decoded?.quickNotes?.firstOrNull()?.isPinned == true)
    }

    @Test
    fun morningBriefingFormatter_computesWorkspaceCountsAndNextTrigger() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 7, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis
        val hospDueToday = sampleTask("MED-401", TaskStatus.TO_DO, now + 3_600_000L, workspace = Workspace.HOSPITAL)
        val personalDueToday = sampleTask("PER-401", TaskStatus.TO_DO, now + 7_200_000L, workspace = Workspace.PERSONAL)
        val overdueTask = sampleTask("MED-402", TaskStatus.IN_PROGRESS, now - 24L * 3_600_000L, workspace = Workspace.HOSPITAL)

        val summary = MorningBriefingFormatter.buildSummaryMessage(
            tasks = listOf(hospDueToday, personalDueToday, overdueTask),
            personalWorkspaceName = "MyDesk",
            nowMillis = now
        )
        assertTrue(summary.contains("1 Hospital"))
        assertTrue(summary.contains("1 MyDesk"))
        assertTrue(summary.contains("1 overdue"))

        val sameDayTrigger = MorningBriefingFormatter.computeNextTriggerMillis(8 * 60, nowMillis = now)
        val sameDayCal = Calendar.getInstance().apply { timeInMillis = sameDayTrigger }
        assertEquals(15, sameDayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(8, sameDayCal.get(Calendar.HOUR_OF_DAY))

        val nextDayTrigger = MorningBriefingFormatter.computeNextTriggerMillis(6 * 60, nowMillis = now)
        val nextDayCal = Calendar.getInstance().apply { timeInMillis = nextDayTrigger }
        assertEquals(16, nextDayCal.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun dateTimeUtils_snoozeTomorrowAndReschedulePreserveTimeOfDay() {
        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 10, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dueCal = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 10, 16, 45, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val snoozed = DateTimeUtils.computeSnoozeTomorrowMillis(dueCal.timeInMillis, nowCal.timeInMillis)
        val snoozedCal = Calendar.getInstance().apply { timeInMillis = snoozed }
        assertEquals(11, snoozedCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(16, snoozedCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, snoozedCal.get(Calendar.MINUTE))

        val newDateCal = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 20, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val rescheduled = DateTimeUtils.rescheduleDateKeepingTime(dueCal.timeInMillis, newDateCal.timeInMillis)
        val resCal = Calendar.getInstance().apply { timeInMillis = rescheduled }
        assertEquals(20, resCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(16, resCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, resCal.get(Calendar.MINUTE))
    }

    @Test
    fun pinCryptoHelper_hashesAndVerifiesPinAndNormalizedAnswers() {
        val pinSalt = com.example.security.PinCryptoHelper.generateSaltHex()
        val pinHash = com.example.security.PinCryptoHelper.hashSecret("482910", pinSalt, isAnswer = false)
        assertTrue(com.example.security.PinCryptoHelper.verifySecret("482910", pinSalt, pinHash, isAnswer = false))
        assertFalse(com.example.security.PinCryptoHelper.verifySecret("482911", pinSalt, pinHash, isAnswer = false))

        val ansSalt = com.example.security.PinCryptoHelper.generateSaltHex()
        val ansHash = com.example.security.PinCryptoHelper.hashSecret("  St. Jude Hospital ", ansSalt, isAnswer = true)
        assertTrue(com.example.security.PinCryptoHelper.verifySecret("st. jude hospital", ansSalt, ansHash, isAnswer = true))
        assertFalse(com.example.security.PinCryptoHelper.verifySecret("City General", ansSalt, ansHash, isAnswer = true))
    }

    @Test
    fun autoLockTiming_parsesValidAndFallbackValues() {
        assertEquals(
            com.example.security.AutoLockTiming.FIVE_MINUTES,
            com.example.security.AutoLockTiming.fromString("FIVE_MINUTES")
        )
        assertEquals(
            com.example.security.AutoLockTiming.IMMEDIATE,
            com.example.security.AutoLockTiming.fromString("UNKNOWN")
        )
    }

    @Test
    fun backupSerializer_v5PreservesUserProfileAndContactId() {
        val serializer = BackupSerializer()
        val payload = DiaryBackupPayload(
            schemaVersion = 5,
            exportedAtMillis = 1_700_000_000_000L,
            preReminderMinutes = 30,
            userFullName = "Dr. Meera Iyer",
            userDesignation = "Medical Superintendent",
            userOrganization = "City General Hospital",
            userPhone = "+919800011223",
            userEmail = "meera.iyer@cityhospital.org",
            departments = emptyList(),
            contacts = emptyList(),
            tasks = listOf(
                TaskBackup(
                    id = 5L,
                    ticketId = "MED-105",
                    title = "Review OT Schedule",
                    notes = "",
                    ownership = TaskOwnership.ASSIGNED.name,
                    department = "ICU",
                    priority = TaskPriority.HIGH.name,
                    status = TaskStatus.TO_DO.name,
                    dueAtMillis = 1_700_010_000_000L,
                    contactId = 42L,
                    assigneeContactId = 42L,
                    assigneeName = "Dr. Arjun Rao",
                    assigneePhone = "+919800099887",
                    assigneeEmail = "arjun@cityhospital.org",
                    reminderEnabled = true,
                    createdAtMillis = 1_700_000_000_000L,
                    updatedAtMillis = 1_700_000_000_000L,
                    completedAtMillis = null
                )
            ),
            followUpNotes = emptyList()
        )

        val decoded = serializer.fromJson(serializer.toJson(payload))
        assertNotNull(decoded)
        assertEquals(5, decoded?.schemaVersion)
        assertEquals("Dr. Meera Iyer", decoded?.userFullName)
        assertEquals("Medical Superintendent", decoded?.userDesignation)
        assertEquals("City General Hospital", decoded?.userOrganization)
        assertEquals("+919800011223", decoded?.userPhone)
        assertEquals("meera.iyer@cityhospital.org", decoded?.userEmail)
        assertEquals(42L, decoded?.tasks?.firstOrNull()?.contactId)
    }

    @Test
    fun communicationUtils_appendsUserProfileSenderSignatureWhenConfigured() {
        val profile = UserProfile(
            fullName = "Dr. Meera Iyer",
            designation = "Hospital Administrator",
            organization = "Metro Care Hospital",
            phone = "+91 98111 22334",
            email = "meera@metrocare.org"
        )
        val sig = CommunicationUtils.formatSenderSignature(profile)
        assertTrue(sig.contains("Dr. Meera Iyer"))
        assertTrue(sig.contains("Hospital Administrator"))
        assertTrue(sig.contains("Metro Care Hospital"))
        assertTrue(sig.contains("+91 98111 22334"))

        val task = sampleTask("MED-501", TaskStatus.PENDING, 1_700_000_000_000L)
        val msg = CommunicationUtils.buildTaskReminderMessage(task, userProfile = profile)
        assertTrue(msg.endsWith(sig))

        val emptySig = CommunicationUtils.formatSenderSignature(UserProfile())
        assertEquals("", emptySig)
    }

    @Test
    fun handoverReportGenerator_includesUserProfileAndFormatsTimestampedFilename() {
        val now = 1_700_000_000_000L
        val hospTask = sampleTask("MED-601", TaskStatus.IN_PROGRESS, now + 3_600_000L)
        val personalTask = sampleTask("PER-601", TaskStatus.TO_DO, now + 3_600_000L, workspace = Workspace.PERSONAL)
        val profile = UserProfile(
            fullName = "Suresh Menon",
            designation = "Operations Lead",
            organization = "Apex Medical Center",
            phone = "+919822001122",
            email = "suresh@apexmed.org"
        )

        val summary = HandoverReportGenerator.buildHandoverTextSummary(
            tasks = listOf(hospTask, personalTask),
            userProfile = profile,
            nowMillis = now
        )
        assertTrue(summary.contains("Suresh Menon"))
        assertTrue(summary.contains("Operations Lead"))
        assertTrue(summary.contains("Apex Medical Center"))
        assertTrue(summary.contains("MED-601"))
        assertFalse(summary.contains("PER-601"))

        val fileName = HandoverReportGenerator.defaultTimestampedPdfFileName(now)
        assertTrue(fileName.startsWith("MedDesk_Handover_"))
        assertTrue(fileName.endsWith(".pdf"))
    }

    @Test
    fun dateTimeUtils_normalizesSecondsAndMillisecondsToExactMinute() {
        val dirtyCal = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 15, 10, 30, 47)
            set(Calendar.MILLISECOND, 835)
        }
        val normalized = DateTimeUtils.normalizeToMinuteMillis(dirtyCal.timeInMillis)
        val normCal = Calendar.getInstance().apply { timeInMillis = normalized }
        assertEquals(10, normCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, normCal.get(Calendar.MINUTE))
        assertEquals(0, normCal.get(Calendar.SECOND))
        assertEquals(0, normCal.get(Calendar.MILLISECOND))

        val nextDue = DateTimeUtils.computeNextDueMillis(
            baseDueMillis = dirtyCal.timeInMillis,
            recurrence = TaskRecurrence.DAILY,
            nowMillis = dirtyCal.timeInMillis
        )
        val nextCal = Calendar.getInstance().apply { timeInMillis = nextDue }
        assertEquals(0, nextCal.get(Calendar.SECOND))
        assertEquals(0, nextCal.get(Calendar.MILLISECOND))

        val snoozeTomorrow = DateTimeUtils.computeSnoozeTomorrowMillis(
            currentDueMillis = dirtyCal.timeInMillis,
            nowMillis = dirtyCal.timeInMillis
        )
        val snoozeCal = Calendar.getInstance().apply { timeInMillis = snoozeTomorrow }
        assertEquals(0, snoozeCal.get(Calendar.SECOND))
        assertEquals(0, snoozeCal.get(Calendar.MILLISECOND))
    }

    @Test
    fun reminderScheduler_usesDedicatedSoundAndSilentV2Channels() {
        assertEquals("hospadmin_task_reminders", ReminderScheduler.LEGACY_CHANNEL_ID)
        assertEquals("meddesk_reminders_sound_v2", ReminderScheduler.CHANNEL_ID)
        assertEquals("meddesk_reminders_silent_v2", ReminderScheduler.SILENT_CHANNEL_ID)
    }

    @Test
    fun photoAttachmentUtils_serializesCaptionsAndSupportsLegacyPaths() {
        val attachments = listOf(
            PhotoAttachment("/data/files/p1.jpg", "Broken ICU AC compressor plate"),
            PhotoAttachment("/data/files/p2.jpg", "  Meter gauge reading  ")
        )
        val json = PhotoAttachmentUtils.serializePhotoAttachments(attachments)
        assertTrue(json.startsWith("["))

        val parsed = PhotoAttachmentUtils.parsePhotoAttachments(json)
        assertEquals(2, parsed.size)
        assertEquals("/data/files/p1.jpg", parsed[0].path)
        assertEquals("Broken ICU AC compressor plate", parsed[0].caption)
        assertEquals("/data/files/p2.jpg", parsed[1].path)
        assertEquals("Meter gauge reading", parsed[1].caption)

        // Legacy pipe-delimited paths without captions still parse cleanly
        val legacyParsed = PhotoAttachmentUtils.parsePhotoAttachments("/data/files/a.jpg|/data/files/b.jpg")
        assertEquals(2, legacyParsed.size)
        assertEquals("/data/files/a.jpg", legacyParsed[0].path)
        assertEquals("", legacyParsed[0].caption)
        assertEquals("/data/files/b.jpg", legacyParsed[1].path)

        val entity = sampleTask("MED-701", TaskStatus.DONE, 1_700_010_000_000L, completedAtMillis = 1_700_020_000_000L)
            .copy(photoPaths = json)
        assertEquals(2, entity.photoAttachments.size)
        assertEquals(listOf("/data/files/p1.jpg", "/data/files/p2.jpg"), entity.photoPathList)
        assertEquals("Broken ICU AC compressor plate", entity.photoAttachments[0].caption)
    }

    @Test
    fun appFontScale_andBackupPreserveFontScaleAndTaskTimestamps() {
        assertEquals(AppFontScale.SMALL, AppFontScale.fromScale(0.9f))
        assertEquals(AppFontScale.NORMAL, AppFontScale.fromScale(null))
        assertEquals(AppFontScale.LARGE, AppFontScale.fromScale(1.15f))
        assertEquals(AppFontScale.EXTRA_LARGE, AppFontScale.fromScale(1.3f))

        val photoJson = PhotoAttachmentUtils.serializePhotoAttachments(
            listOf(PhotoAttachment("/data/files/panel.jpg", "Main electrical panel"))
        )
        val serializer = BackupSerializer()
        val payload = DiaryBackupPayload(
            schemaVersion = 5,
            exportedAtMillis = 1_700_000_000_000L,
            preReminderMinutes = 30,
            fontScale = 1.3f,
            departments = emptyList(),
            contacts = emptyList(),
            tasks = listOf(
                TaskBackup(
                    id = 5L,
                    ticketId = "MED-702",
                    title = "Panel Inspection",
                    notes = "",
                    ownership = TaskOwnership.MY_TASK.name,
                    department = "Maintenance",
                    priority = TaskPriority.HIGH.name,
                    status = TaskStatus.DONE.name,
                    dueAtMillis = 1_700_010_000_000L,
                    assigneeContactId = null,
                    assigneeName = "",
                    assigneePhone = "",
                    assigneeEmail = "",
                    reminderEnabled = false,
                    photoPaths = photoJson,
                    createdAtMillis = 1_700_000_000_000L,
                    updatedAtMillis = 1_700_020_000_000L,
                    completedAtMillis = 1_700_020_000_000L
                )
            ),
            followUpNotes = emptyList()
        )
        val decoded = serializer.fromJson(serializer.toJson(payload))
        assertNotNull(decoded)
        assertEquals(1.3f, decoded?.fontScale ?: 0f, 0.001f)
        val decodedTask = decoded?.tasks?.firstOrNull()
        assertNotNull(decodedTask)
        assertEquals(1_700_000_000_000L, decodedTask?.createdAtMillis)
        assertEquals(1_700_020_000_000L, decodedTask?.completedAtMillis)
        val parsedAttachments = PhotoAttachmentUtils.parsePhotoAttachments(decodedTask?.photoPaths)
        assertEquals("Main electrical panel", parsedAttachments.firstOrNull()?.caption)
    }

    @Test
    fun excelExporter_formatsFilenamesAndEscapesXmlSafely() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 3, 14, 5, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val task = sampleTask("MED-104", TaskStatus.TO_DO, cal.timeInMillis)
        val expectedDate = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(cal.timeInMillis))
        val expectedStamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(cal.timeInMillis))

        assertEquals(
            "MedDesk_MED104_$expectedDate.xlsx",
            ExcelExporter.defaultSingleTaskFileName(task, cal.timeInMillis)
        )
        assertEquals(
            "MedDesk_Tasks_$expectedStamp.xlsx",
            ExcelExporter.defaultMultiTaskFileName(cal.timeInMillis)
        )
        assertEquals("A", ExcelExporter.columnLetter(0))
        assertEquals("P", ExcelExporter.columnLetter(15))
        assertEquals("U", ExcelExporter.columnLetter(20))

        val escaped = ExcelExporter.escapeXmlText("A & B <tag> \"quote\" 'apos'\u0000\u000B\nLine2")
        assertEquals("A &amp; B &lt;tag&gt; &quot;quote&quot; &apos;apos&apos;\nLine2", escaped)
    }

    @Test
    fun excelExporter_generatesValidXlsxWithoutImagesAndOrdersNotesChronologically() {
        val t1 = sampleTask("MED-104", TaskStatus.IN_PROGRESS, 1_700_020_000_000L)
            .copy(
                id = 10L,
                title = "ICU Oxygen & Valve <Check>",
                notes = "Verify primary manifold\nCheck backup"
            )
        val t2 = sampleTask("PER-202", TaskStatus.DONE, 1_700_030_000_000L, completedAtMillis = 1_700_040_000_000L, workspace = Workspace.PERSONAL)
            .copy(id = 11L, ownership = TaskOwnership.MY_TASK.name)

        // Supply notes out of chronological order to verify ascending sort
        val notesMap = mapOf(
            10L to listOf(
                FollowUpNoteEntity(id = 2L, taskId = 10L, note = "Second check", createdAtMillis = 1_700_010_000_000L),
                FollowUpNoteEntity(id = 1L, taskId = 10L, note = "First check", createdAtMillis = 1_700_005_000_000L)
            )
        )

        val baos = ByteArrayOutputStream()
        ExcelExporter.writeXlsxToStream(
            tasks = listOf(t1, t2),
            notesByTaskId = notesMap,
            personalWorkspaceName = "MyDesk",
            outputStream = baos
        )

        val entries = unzipEntries(baos.toByteArray())
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("_rels/.rels"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/_rels/workbook.xml.rels"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertFalse(entries.containsKey("xl/drawings/drawing1.xml"))
        assertFalse(entries.containsKey("xl/worksheets/_rels/sheet1.xml.rels"))

        val sheetXml = entries.getValue("xl/worksheets/sheet1.xml").toString(Charsets.UTF_8)
        assertFalse(sheetXml.contains("<drawing"))
        assertEquals(21, ExcelExporter.COLUMN_HEADERS.size)
        ExcelExporter.COLUMN_HEADERS.forEach { header ->
            assertTrue("Missing header $header", sheetXml.contains(ExcelExporter.escapeXmlText(header)))
        }
        assertTrue(sheetXml.contains("ICU Oxygen &amp; Valve &lt;Check&gt;"))
        assertTrue(sheetXml.contains(">MedDesk<"))
        assertTrue(sheetXml.contains(">MyDesk<"))
        val firstIdx = sheetXml.indexOf("First check")
        val secondIdx = sheetXml.indexOf("Second check")
        assertTrue(firstIdx in 0 until secondIdx)
    }

    @Test
    fun excelExporter_embedsScaledImagesIntoCorrectColumnsWithRowHeight95() {
        val attachmentsJson = PhotoAttachmentUtils.serializePhotoAttachments(
            listOf(
                PhotoAttachment("/tmp/fake1.jpg", "Compressor plate"),
                PhotoAttachment("/tmp/fake2.jpg", "Gauge reading")
            )
        )
        val taskWithPhotos = sampleTask("MED-109", TaskStatus.PENDING, 1_700_020_000_000L)
            .copy(id = 99L, photoPaths = attachmentsJson)

        val dummyJpeg1 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2)
        val dummyJpeg2 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 3, 4)

        val baos = ByteArrayOutputStream()
        ExcelExporter.writeXlsxToStream(
            tasks = listOf(taskWithPhotos),
            notesByTaskId = emptyMap(),
            personalWorkspaceName = "MyDesk",
            outputStream = baos,
            thumbnailLoader = { path ->
                when (path) {
                    "/tmp/fake1.jpg" -> EmbeddedThumbnail(dummyJpeg1, 320, 240)
                    "/tmp/fake2.jpg" -> EmbeddedThumbnail(dummyJpeg2, 240, 320)
                    else -> null
                }
            }
        )

        val entries = unzipEntries(baos.toByteArray())
        assertTrue(entries.containsKey("xl/worksheets/_rels/sheet1.xml.rels"))
        assertTrue(entries.containsKey("xl/drawings/drawing1.xml"))
        assertTrue(entries.containsKey("xl/drawings/_rels/drawing1.xml.rels"))
        assertTrue(entries.containsKey("xl/media/image1.jpg"))
        assertTrue(entries.containsKey("xl/media/image2.jpg"))

        val contentTypes = entries.getValue("[Content_Types].xml").toString(Charsets.UTF_8)
        assertTrue(contentTypes.contains("Extension=\"jpg\""))
        assertTrue(contentTypes.contains("/xl/drawings/drawing1.xml"))

        val sheetXml = entries.getValue("xl/worksheets/sheet1.xml").toString(Charsets.UTF_8)
        assertTrue(sheetXml.contains("ht=\"95\" customHeight=\"1\""))
        assertTrue(sheetXml.contains("<drawing r:id=\"rId1\"/>"))
        assertTrue(sheetXml.contains("Compressor plate"))
        assertTrue(sheetXml.contains("Gauge reading"))

        val drawingXml = entries.getValue("xl/drawings/drawing1.xml").toString(Charsets.UTF_8)
        assertTrue(drawingXml.contains("<xdr:col>15</xdr:col>"))
        assertTrue(drawingXml.contains("<xdr:col>17</xdr:col>"))
        assertTrue(drawingXml.contains("<xdr:row>1</xdr:row>"))
        assertFalse(drawingXml.contains(">-"))
    }

    @Test
    fun dateTimeUtils_archiveThresholdIdentifiesTasksOlderThan90Days() {
        val now = 1_800_000_000_000L
        val recentDone = sampleTask(
            ticketId = "MED-801",
            status = TaskStatus.DONE,
            dueAtMillis = now - 86_400_000L,
            completedAtMillis = now - (30L * 86_400_000L)
        )
        val oldDone = sampleTask(
            ticketId = "MED-802",
            status = TaskStatus.DONE,
            dueAtMillis = now - (100L * 86_400_000L),
            completedAtMillis = now - (91L * 86_400_000L)
        )
        val oldOpen = sampleTask(
            ticketId = "MED-803",
            status = TaskStatus.PENDING,
            dueAtMillis = now - (120L * 86_400_000L),
            completedAtMillis = null
        )

        assertFalse(DateTimeUtils.isArchivedCompletedTask(recentDone, now))
        assertTrue(DateTimeUtils.isArchivedCompletedTask(oldDone, now))
        assertFalse(DateTimeUtils.isArchivedCompletedTask(oldOpen, now))
    }

    @Test
    fun backupZipHelper_roundTripPreservesPhotosRemapsPathsAndBlocksZipSlip() {
        val tempRoot = Files.createTempDirectory("meddesk_zip_test").toFile()
        try {
            val sourceDir = File(tempRoot, "src_photos").apply { mkdirs() }
            val restoreDir = File(tempRoot, "dst_photos").apply { mkdirs() }
            val srcPhoto = File(sourceDir, "ward_check_1.jpg")
            val photoBytes = byteArrayOf(1, 2, 3, 4, 5, 6, 7)
            srcPhoto.writeBytes(photoBytes)
            File(sourceDir, "cam_tmp_ignored.jpg").writeBytes(byteArrayOf(9, 9))

            val serializer = BackupSerializer()
            val payload = DiaryBackupPayload(
                schemaVersion = 5,
                exportedAtMillis = 1_750_000_000_000L,
                preReminderMinutes = 30,
                departments = emptyList(),
                contacts = emptyList(),
                tasks = listOf(
                    TaskBackup(
                        id = 1L,
                        ticketId = "MED-901",
                        title = "Pump Inspection",
                        notes = "",
                        ownership = TaskOwnership.MY_TASK.name,
                        department = "Biomedical",
                        priority = TaskPriority.HIGH.name,
                        status = TaskStatus.TO_DO.name,
                        dueAtMillis = 1_750_010_000_000L,
                        assigneeContactId = null,
                        assigneeName = "",
                        assigneePhone = "",
                        assigneeEmail = "",
                        reminderEnabled = true,
                        photoPaths = PhotoAttachmentUtils.serializePhotoAttachments(
                            listOf(PhotoAttachment(srcPhoto.absolutePath, "Valve label"))
                        ),
                        createdAtMillis = 1_750_000_000_000L,
                        updatedAtMillis = 1_750_000_000_000L,
                        completedAtMillis = null
                    )
                ),
                followUpNotes = emptyList()
            )
            val json = serializer.toJson(payload)

            val zipOut = ByteArrayOutputStream()
            val writtenPhotos = BackupZipHelper.writeZipBackupToStream(json, sourceDir, zipOut)
            assertEquals(1, writtenPhotos)

            val extracted = BackupZipHelper.extractZipBackupFromStream(
                inputStream = ByteArrayInputStream(zipOut.toByteArray()),
                targetPhotosDir = restoreDir,
                serializer = serializer
            )
            assertEquals(1, extracted.photosRestored)
            val restoredFile = File(restoreDir, "ward_check_1.jpg")
            assertTrue(restoredFile.exists())
            assertTrue(restoredFile.readBytes().contentEquals(photoBytes))

            val decoded = serializer.fromJson(extracted.payloadJson)
            val restoredAttachments = PhotoAttachmentUtils.parsePhotoAttachments(decoded?.tasks?.firstOrNull()?.photoPaths)
            assertEquals(restoredFile.absolutePath, restoredAttachments.firstOrNull()?.path)
            assertEquals("Valve label", restoredAttachments.firstOrNull()?.caption)

            // Verify ZipSlip traversal entry is ignored safely
            val maliciousZip = ByteArrayOutputStream()
            ZipOutputStream(maliciousZip).use { zos ->
                zos.putNextEntry(ZipEntry(BackupZipHelper.BACKUP_JSON_ENTRY))
                zos.write(json.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("task_photos/../../evil.txt"))
                zos.write("bad".toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            val safeExtractDir = File(tempRoot, "safe_dst").apply { mkdirs() }
            val safeBundle = BackupZipHelper.extractZipBackupFromStream(
                inputStream = ByteArrayInputStream(maliciousZip.toByteArray()),
                targetPhotosDir = safeExtractDir,
                serializer = serializer
            )
            assertEquals(0, safeBundle.photosRestored)
            assertFalse(File(tempRoot, "evil.txt").exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun appUpdater_manifestParsingVersionCheckAndHttpsValidation() {
        val validJson = """
            {
              "versionCode": 999,
              "versionName": "9.9.9",
              "changelog": "Cloud Sync & ZIP Backup",
              "apkUrl": "https://github.com/org/repo/releases/download/v9.9.9/app-release.apk"
            }
        """.trimIndent()
        val parsed = AppUpdater.parseUpdateManifest(validJson)
        assertNotNull(parsed)
        assertEquals(999, parsed?.versionCode)
        assertEquals("9.9.9", parsed?.versionName)
        assertTrue(AppUpdater.isNewerVersion(remoteVersionCode = 999, currentVersionCode = 1))
        assertFalse(AppUpdater.isNewerVersion(remoteVersionCode = 1, currentVersionCode = 1))
        assertTrue(AppUpdater.isValidHttpsUrl("https://github.com/org/repo/releases/latest/download/version.json"))
        assertFalse(AppUpdater.isValidHttpsUrl("http://insecure.example.com/version.json"))
        assertNull(AppUpdater.parseUpdateManifest("""{"versionCode":0,"versionName":"","apkUrl":""}"""))
    }

    @Test
    fun syncKeyUtils_andOrphanCleanupWorkSafely() {
        val task = sampleTask("MED-101", TaskStatus.TO_DO, 1_700_000_000_000L)
        val taskKey1 = SyncKeyUtils.taskSyncKey(task)
        val taskKey2 = SyncKeyUtils.taskSyncKey(task)
        assertEquals(taskKey1, taskKey2)
        assertTrue(taskKey1.startsWith("task_HOSPITAL_MED-101_"))

        val contact = ContactEntity(
            id = 1L,
            name = "Dr. A",
            roleOrDepartment = "ICU",
            phone = "+919800011223",
            email = "a@hospital.org",
            createdAtMillis = 12345L,
            workspace = Workspace.HOSPITAL.name
        )
        assertEquals("contact_HOSPITAL_12345", SyncKeyUtils.contactSyncKey(contact))

        val dept = DepartmentEntity(name = "Emergency & Trauma", workspace = Workspace.HOSPITAL.name)
        assertFalse(SyncKeyUtils.departmentSyncKey(dept).contains(" "))
        assertFalse(SyncKeyUtils.departmentSyncKey(dept).contains("&"))

        val note = QuickNoteEntity(id = 1L, workspace = Workspace.PERSONAL.name, title = "Note", content = "Body", createdAt = 999L, updatedAt = 999L)
        assertEquals("qnote_PERSONAL_999", SyncKeyUtils.quickNoteSyncKey(note))

        val sub = SubtaskEntity(id = 1L, taskId = 1L, title = "Check meter", sortOrder = 0)
        assertTrue(SyncKeyUtils.subtaskSyncKey(taskKey1, sub).startsWith("sub_"))

        val tempDir = Files.createTempDirectory("meddesk_orphan_test").toFile()
        try {
            val sharedFile = File(tempDir, "shared.jpg").apply { writeBytes(byteArrayOf(1)) }
            val unusedFile = File(tempDir, "unused.jpg").apply { writeBytes(byteArrayOf(2)) }
            PhotoAttachmentUtils.deleteUnusedPhotoPaths(
                photosDir = tempDir,
                candidatePaths = listOf(sharedFile.absolutePath, unusedFile.absolutePath),
                stillReferencedPaths = setOf(sharedFile.absolutePath)
            )
            assertTrue(sharedFile.exists())
            assertFalse(unusedFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun unzipEntries(zipBytes: ByteArray): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                result[entry.name] = zis.readBytes()
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return result
    }

    private fun sampleTask(
        ticketId: String,
        status: TaskStatus,
        dueAtMillis: Long?,
        completedAtMillis: Long? = null,
        workspace: Workspace = Workspace.HOSPITAL
    ) = TaskEntity(
        id = 1L,
        ticketId = ticketId,
        title = "Oxygen Manifold Check",
        notes = "Verify pressure gauges",
        ownership = TaskOwnership.ASSIGNED.name,
        department = "Biomedical",
        priority = TaskPriority.URGENT.name,
        status = status.name,
        dueAtMillis = dueAtMillis,
        assigneeContactId = null,
        assigneeName = "Ramesh Nair",
        assigneePhone = "+919845012345",
        assigneeEmail = "ramesh.nair@hospitalops.org",
        reminderEnabled = true,
        recurrence = TaskRecurrence.NONE.name,
        photoPaths = "",
        workspace = workspace.name,
        createdAtMillis = 1_700_000_000_000L,
        updatedAtMillis = 1_700_000_000_000L,
        completedAtMillis = completedAtMillis
    )
}
