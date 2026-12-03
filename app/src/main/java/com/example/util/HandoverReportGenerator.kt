package com.example.util

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.local.TaskEntity
import com.example.data.model.TaskStatus
import com.example.data.preferences.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class HandoverSnapshot(
    val generatedAtMillis: Long,
    val completedToday: List<TaskEntity>,
    val inProgress: List<TaskEntity>,
    val pendingOrToDo: List<TaskEntity>,
    val overdueCount: Int
)

data class SavedPdfResult(
    val uri: Uri,
    val displayName: String,
    val folderLabel: String
)

object HandoverReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2f)

    fun buildSnapshot(
        tasks: List<TaskEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): HandoverSnapshot {
        // Strictly scope Hospital End-of-Day Handover reports to Hospital tasks only
        val hospitalTasks = tasks.filter { it.workspaceEnum == com.example.data.model.Workspace.HOSPITAL }

        val completedToday = hospitalTasks
            .filter { DateTimeUtils.isCompletedToday(it, nowMillis) }
            .sortedByDescending { it.completedAtMillis ?: it.updatedAtMillis }

        val inProgress = hospitalTasks
            .filter { it.statusEnum == TaskStatus.IN_PROGRESS }
            .sortedWith(
                compareByDescending<TaskEntity> { DateTimeUtils.isOverdue(it, nowMillis) }
                    .thenBy { it.priorityEnum.sortWeight }
                    .thenBy { it.dueAtMillis ?: Long.MAX_VALUE }
            )

        val pendingOrToDo = hospitalTasks
            .filter { it.statusEnum == TaskStatus.PENDING || it.statusEnum == TaskStatus.TO_DO }
            .sortedWith(
                compareByDescending<TaskEntity> { DateTimeUtils.isOverdue(it, nowMillis) }
                    .thenBy { it.priorityEnum.sortWeight }
                    .thenBy { it.dueAtMillis ?: Long.MAX_VALUE }
            )

        val overdueCount = hospitalTasks.count { DateTimeUtils.isOverdue(it, nowMillis) }

        return HandoverSnapshot(
            generatedAtMillis = nowMillis,
            completedToday = completedToday,
            inProgress = inProgress,
            pendingOrToDo = pendingOrToDo,
            overdueCount = overdueCount
        )
    }

    fun defaultPdfFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
        return "MedDesk_Handover_$stamp.pdf"
    }

    fun defaultTimestampedPdfFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
        return "MedDesk_Handover_$stamp.pdf"
    }

    fun buildHandoverTextSummary(
        tasks: List<TaskEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        userProfile: UserProfile? = null
    ): String {
        val snapshot = buildSnapshot(tasks, nowMillis)
        return buildString {
            append("MedDesk — End-of-Day Shift Handover\n")
            if (userProfile != null && userProfile.isConfigured) {
                val orgLine = listOf(
                    userProfile.fullName.trim(),
                    userProfile.designation.trim(),
                    userProfile.organization.trim()
                ).filter { it.isNotEmpty() }.joinToString(" • ")
                if (orgLine.isNotEmpty()) {
                    append("Prepared by: $orgLine\n")
                }
                val contactLine = listOf(
                    userProfile.phone.trim(),
                    userProfile.email.trim()
                ).filter { it.isNotEmpty() }.joinToString(" | ")
                if (contactLine.isNotEmpty()) {
                    append("Contact: $contactLine\n")
                }
            }
            append("Generated: ${DateTimeUtils.formatDateTime(snapshot.generatedAtMillis)}\n")
            append(
                "Summary: ${snapshot.completedToday.size} Completed Today | " +
                    "${snapshot.inProgress.size} In Progress | " +
                    "${snapshot.pendingOrToDo.size} Pending/To Do | " +
                    "${snapshot.overdueCount} Overdue\n"
            )

            append("\n=== COMPLETED TODAY (${snapshot.completedToday.size}) ===\n")
            if (snapshot.completedToday.isEmpty()) {
                append("• None recorded today.\n")
            } else {
                snapshot.completedToday.forEachIndexed { idx, task ->
                    val assignee = if (task.assigneeName.isNotBlank()) " • ${task.assigneeName}" else ""
                    append("${idx + 1}. [${task.ticketId}] ${task.title} (${task.department}$assignee)\n")
                }
            }

            append("\n=== IN PROGRESS (${snapshot.inProgress.size}) ===\n")
            if (snapshot.inProgress.isEmpty()) {
                append("• None currently in progress.\n")
            } else {
                snapshot.inProgress.forEachIndexed { idx, task ->
                    val aging = DateTimeUtils.formatOverdueAging(task, nowMillis)
                    val dueText = aging ?: (task.dueAtMillis?.let { DateTimeUtils.formatDueSummary(task, nowMillis) } ?: "No due date")
                    val assignee = if (task.assigneeName.isNotBlank()) " • ${task.assigneeName}" else ""
                    append("${idx + 1}. [${task.ticketId}] ${task.title}\n")
                    append("   ${task.department} • ${task.priorityEnum.label} • $dueText$assignee\n")
                }
            }

            append("\n=== PENDING / TO DO (${snapshot.pendingOrToDo.size}) ===\n")
            if (snapshot.pendingOrToDo.isEmpty()) {
                append("• No pending follow-ups.\n")
            } else {
                snapshot.pendingOrToDo.forEachIndexed { idx, task ->
                    val aging = DateTimeUtils.formatOverdueAging(task, nowMillis)
                    val dueText = aging ?: (task.dueAtMillis?.let { DateTimeUtils.formatDueSummary(task, nowMillis) } ?: "No due date")
                    val assignee = if (task.assigneeName.isNotBlank()) " • ${task.assigneeName}" else ""
                    append("${idx + 1}. [${task.ticketId}] ${task.title} [${task.statusEnum.label}]\n")
                    append("   ${task.department} • ${task.priorityEnum.label} • $dueText$assignee\n")
                }
            }
        }.trim()
    }

    fun writeHandoverPdfToStream(
        tasks: List<TaskEntity>,
        outputStream: OutputStream,
        nowMillis: Long = System.currentTimeMillis(),
        userProfile: UserProfile? = null
    ) {
        val snapshot = buildSnapshot(tasks, nowMillis)
        val document = PdfDocument()

        try {
            val headerBgPaint = Paint().apply { color = Color.parseColor("#0F766E") }
            val headerTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val headerSubtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CCFBF1")
                textSize = 10f
            }
            val statBoxPaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
            val statValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val statLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.5f
            }
            val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F766E")
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val itemTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val itemMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                textSize = 9.5f
            }
            val overdueMetaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B91C1C")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 8.5f
            }

            val profileOrgTitle = userProfile?.organization?.trim()?.takeIf { it.isNotEmpty() }
            val profileByline = if (userProfile != null && userProfile.isConfigured) {
                listOf(
                    userProfile.fullName.trim(),
                    userProfile.designation.trim(),
                    userProfile.organization.trim()
                ).filter { it.isNotEmpty() }.joinToString(" • ")
            } else {
                ""
            }
            val profileContactLine = if (userProfile != null && userProfile.isConfigured) {
                listOf(
                    userProfile.phone.trim(),
                    userProfile.email.trim()
                ).filter { it.isNotEmpty() }.joinToString(" | ")
            } else {
                ""
            }

            val footerBaseText = buildString {
                append(profileOrgTitle ?: "MedDesk Hospital Administration Diary")
                if (profileByline.isNotEmpty() && profileOrgTitle == null) {
                    append(" • $profileByline")
                } else if (userProfile?.fullName?.isNotBlank() == true) {
                    append(" • ${userProfile.fullName.trim()}")
                }
                if (profileContactLine.isNotEmpty()) {
                    append(" • $profileContactLine")
                }
            }

            var pageNumber = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas

            val hasProfileBanner = profileByline.isNotEmpty() || profileContactLine.isNotEmpty()
            val bannerHeight = if (hasProfileBanner) 98f else 78f

            // First page header banner
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), bannerHeight, headerBgPaint)
            canvas.drawText(
                profileOrgTitle?.let { "$it — End-of-Day Handover" } ?: "MedDesk — End-of-Day Handover Report",
                MARGIN_H,
                32f,
                headerTitlePaint
            )
            canvas.drawText(
                "Generated: ${DateTimeUtils.formatDateTime(snapshot.generatedAtMillis)}",
                MARGIN_H,
                52f,
                headerSubtitlePaint
            )
            if (hasProfileBanner) {
                val detailLine = listOf(profileByline, profileContactLine)
                    .filter { it.isNotEmpty() }
                    .joinToString(" | ")
                val clipped = wrapText(detailLine, headerSubtitlePaint, CONTENT_WIDTH).firstOrNull().orEmpty()
                canvas.drawText(clipped, MARGIN_H, 74f, headerSubtitlePaint)
            }

            var cursorY = bannerHeight + 20f

            // Summary boxes
            val boxGap = 10f
            val boxWidth = (CONTENT_WIDTH - (boxGap * 3f)) / 4f
            val stats = listOf(
                "Completed" to snapshot.completedToday.size.toString(),
                "In Progress" to snapshot.inProgress.size.toString(),
                "Pending/To Do" to snapshot.pendingOrToDo.size.toString(),
                "Overdue" to snapshot.overdueCount.toString()
            )
            stats.forEachIndexed { idx, (label, count) ->
                val left = MARGIN_H + idx * (boxWidth + boxGap)
                canvas.drawRoundRect(left, cursorY, left + boxWidth, cursorY + 48f, 8f, 8f, statBoxPaint)
                canvas.drawText(count, left + 10f, cursorY + 23f, statValuePaint)
                canvas.drawText(label, left + 10f, cursorY + 39f, statLabelPaint)
            }
            cursorY += 68f

            fun drawFooter() {
                val text = "$footerBaseText • Page $pageNumber"
                val clippedFooter = wrapText(text, footerPaint, CONTENT_WIDTH).firstOrNull()
                    ?: "MedDesk • Page $pageNumber"
                canvas.drawText(clippedFooter, MARGIN_H, PAGE_HEIGHT - 20f, footerPaint)
            }

            fun finishPageAndStartNext() {
                drawFooter()
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                canvas = page.canvas
                cursorY = 44f
            }

            fun ensureSpace(neededHeight: Float) {
                if (cursorY + neededHeight > PAGE_HEIGHT - 44f) {
                    finishPageAndStartNext()
                }
            }

            fun drawSection(title: String, items: List<TaskEntity>, emptyLabel: String) {
                ensureSpace(36f)
                canvas.drawText("$title (${items.size})", MARGIN_H, cursorY, sectionTitlePaint)
                cursorY += 8f
                canvas.drawLine(MARGIN_H, cursorY, PAGE_WIDTH - MARGIN_H, cursorY, dividerPaint)
                cursorY += 16f

                if (items.isEmpty()) {
                    ensureSpace(20f)
                    canvas.drawText(emptyLabel, MARGIN_H, cursorY, itemMetaPaint)
                    cursorY += 22f
                    return
                }

                items.forEachIndexed { idx, task ->
                    val titleLines = wrapText(
                        text = "${idx + 1}. [${task.ticketId}] ${task.title}",
                        paint = itemTitlePaint,
                        maxWidth = CONTENT_WIDTH
                    )
                    val aging = DateTimeUtils.formatOverdueAging(task, nowMillis)
                    val dueInfo = aging ?: (task.dueAtMillis?.let { DateTimeUtils.formatDueSummary(task, nowMillis) } ?: "No due date")
                    val assigneeInfo = if (task.assigneeName.isNotBlank()) " • Assignee: ${task.assigneeName}" else ""
                    val metaText = "${task.department} • ${task.priorityEnum.label} • ${task.statusEnum.label} • $dueInfo$assigneeInfo"
                    val metaLines = wrapText(metaText, itemMetaPaint, CONTENT_WIDTH - 12f)

                    val blockHeight = (titleLines.size * 14f) + (metaLines.size * 13f) + 12f
                    ensureSpace(blockHeight)

                    titleLines.forEach { line ->
                        canvas.drawText(line, MARGIN_H, cursorY, itemTitlePaint)
                        cursorY += 14f
                    }
                    val activeMetaPaint = if (aging != null) overdueMetaPaint else itemMetaPaint
                    metaLines.forEach { line ->
                        canvas.drawText(line, MARGIN_H + 12f, cursorY, activeMetaPaint)
                        cursorY += 13f
                    }
                    cursorY += 8f
                }
                cursorY += 8f
            }

            drawSection("Completed Today", snapshot.completedToday, "No tasks marked completed today.")
            drawSection("In Progress", snapshot.inProgress, "No tasks currently in progress.")
            drawSection("Pending / To Do", snapshot.pendingOrToDo, "No pending or to-do tasks remaining.")

            drawFooter()
            document.finishPage(page)

            document.writeTo(outputStream)
            outputStream.flush()
        } finally {
            document.close()
        }
    }

    suspend fun saveHandoverPdfToDownloads(
        context: Context,
        tasks: List<TaskEntity>,
        userProfile: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<SavedPdfResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = defaultTimestampedPdfFileName(nowMillis)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MedDesk")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("Could not create PDF file in Downloads.")
                try {
                    val out = resolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Unable to open Downloads output stream.")
                    out.use { stream ->
                        writeHandoverPdfToStream(tasks, stream, nowMillis, userProfile)
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
                SavedPdfResult(
                    uri = uri,
                    displayName = fileName,
                    folderLabel = "Downloads/MedDesk"
                )
            } else {
                val reportsDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "MedDesk")
                if (!reportsDir.exists()) reportsDir.mkdirs()
                val outFile = File(reportsDir, fileName)
                FileOutputStream(outFile).use { stream ->
                    writeHandoverPdfToStream(tasks, stream, nowMillis, userProfile)
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    PhotoAttachmentUtils.fileProviderAuthority(context),
                    outFile
                )
                SavedPdfResult(
                    uri = uri,
                    displayName = fileName,
                    folderLabel = "Documents/MedDesk"
                )
            }
        }
    }

    suspend fun generateShareableHandoverPdf(
        context: Context,
        tasks: List<TaskEntity>,
        userProfile: UserProfile? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "handover_reports")
            if (!dir.exists()) dir.mkdirs()
            val file = File(dir, defaultTimestampedPdfFileName(nowMillis))
            FileOutputStream(file).use { out ->
                writeHandoverPdfToStream(tasks, out, nowMillis, userProfile)
            }
            FileProvider.getUriForFile(context, PhotoAttachmentUtils.fileProviderAuthority(context), file)
        }
    }

    fun sharePdfReport(context: Context, pdfUri: Uri, subject: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, pdfUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, subject)
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app available to share PDF.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Could not share handover PDF.", Toast.LENGTH_SHORT).show()
        }
    }

    fun openPdfUri(context: Context, pdfUri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(pdfUri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No PDF viewer app installed on this device.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open PDF report.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    current = StringBuilder(word)
                } else {
                    lines.add(word)
                    current = StringBuilder()
                }
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }
        return lines
    }
}
