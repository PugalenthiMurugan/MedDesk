package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.local.TaskEntity
import com.example.data.preferences.UserProfile
import java.net.URLEncoder

object CommunicationUtils {

    fun formatSenderSignature(userProfile: UserProfile?): String {
        if (userProfile == null || !userProfile.isConfigured) return ""
        val identityParts = listOf(
            userProfile.fullName.trim(),
            userProfile.designation.trim(),
            userProfile.organization.trim()
        ).filter { it.isNotEmpty() }
        val phonePart = userProfile.phone.trim()
        val emailPart = userProfile.email.trim()
        val mainText = identityParts.joinToString(", ")
        return when {
            mainText.isNotEmpty() && phonePart.isNotEmpty() -> "— $mainText | $phonePart"
            mainText.isNotEmpty() -> "— $mainText"
            phonePart.isNotEmpty() -> "— $phonePart"
            emailPart.isNotEmpty() -> "— $emailPart"
            else -> ""
        }
    }

    private fun appendSignature(body: String, userProfile: UserProfile?): String {
        val signature = formatSenderSignature(userProfile)
        return if (signature.isBlank()) body else "$body\n\n$signature"
    }

    fun dialNumber(context: Context, phone: String) {
        val cleaned = phone.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No phone number saved.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(cleaned)}"))
        launchSafe(context, intent, "No phone dialer available.")
    }

    fun formatPhoneForWhatsApp(phone: String, defaultCountryCode: String = "+91"): String {
        val trimmed = phone.trim()
        if (trimmed.isEmpty()) return ""

        if (trimmed.startsWith("+")) {
            return trimmed.filter { it.isDigit() }
        }
        if (trimmed.startsWith("00")) {
            return trimmed.drop(2).filter { it.isDigit() }
        }

        val rawDigits = trimmed.filter { it.isDigit() }
        if (rawDigits.isEmpty()) return ""

        val localDigits = rawDigits.trimStart('0')
        if (localDigits.isEmpty()) return ""

        val countryDigits = defaultCountryCode.filter { it.isDigit() }.ifEmpty { "91" }
        return if (localDigits.length <= 10) {
            "$countryDigits$localDigits"
        } else {
            localDigits
        }
    }

    fun openWhatsApp(
        context: Context,
        phone: String,
        message: String,
        defaultCountryCode: String = "+91"
    ) {
        val digitsOnly = formatPhoneForWhatsApp(phone, defaultCountryCode)
        if (digitsOnly.isBlank()) {
            Toast.makeText(context, "Valid phone number required for WhatsApp.", Toast.LENGTH_SHORT).show()
            return
        }
        val encodedText = URLEncoder.encode(message, "UTF-8")
        val url = "https://wa.me/$digitsOnly?text=$encodedText"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        launchSafe(context, intent, "Could not open WhatsApp or browser.")
    }

    fun sendSms(context: Context, phone: String, message: String) {
        val cleaned = phone.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No phone number saved for SMS.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(cleaned)}")).apply {
            putExtra("sms_body", message)
        }
        launchSafe(context, intent, "No SMS app found on this device.")
    }

    fun sendEmail(context: Context, email: String, subject: String, body: String) {
        val cleaned = email.trim()
        if (cleaned.isBlank()) {
            Toast.makeText(context, "No email address saved.", Toast.LENGTH_SHORT).show()
            return
        }
        val mailtoUri = Uri.parse(
            "mailto:${Uri.encode(cleaned)}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
        )
        val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(cleaned))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        launchSafe(context, intent, "No email app found on this device.")
    }

    fun shareText(context: Context, subject: String, text: String) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, subject)
        launchSafe(context, chooser, "No app available to share.")
    }

    fun buildTaskReminderMessage(
        task: TaskEntity,
        userProfile: UserProfile? = null
    ): String {
        val dueText = task.dueAtMillis?.let { DateTimeUtils.formatDateTime(it) } ?: "Not scheduled"
        val assigneeLine = if (task.assigneeName.isNotBlank()) {
            "\nAssigned To: ${task.assigneeName}"
        } else {
            ""
        }
        val notesLine = if (task.notes.isNotBlank()) {
            "\nNotes: ${task.notes}"
        } else {
            ""
        }
        val base = buildString {
            append("MedDesk Task Reminder\n")
            append("Ticket: ${task.ticketId}\n")
            append("Task: ${task.title}\n")
            append("Department: ${task.department}\n")
            append("Priority: ${task.priorityEnum.label} | Status: ${task.statusEnum.label}\n")
            append("Due: $dueText")
            append(assigneeLine)
            append(notesLine)
        }
        return appendSignature(base, userProfile)
    }

    fun buildEmailSubject(task: TaskEntity): String {
        return "[Reminder ${task.ticketId}] ${task.title}"
    }

    fun buildEscalationEmailSubject(
        task: TaskEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val aging = DateTimeUtils.formatOverdueAging(task, nowMillis) ?: "Overdue"
        return "[ESCALATION - $aging] [${task.ticketId}] ${task.title}"
    }

    fun buildEscalationMessage(
        task: TaskEntity,
        nowMillis: Long = System.currentTimeMillis(),
        userProfile: UserProfile? = null
    ): String {
        val aging = DateTimeUtils.formatOverdueAging(task, nowMillis) ?: "Overdue"
        val dueText = task.dueAtMillis?.let { DateTimeUtils.formatDateTime(it) } ?: "Not scheduled"
        val assigneeLine = if (task.assigneeName.isNotBlank()) {
            "\nAssigned To: ${task.assigneeName}"
        } else {
            ""
        }
        val notesLine = if (task.notes.isNotBlank()) {
            "\nNotes: ${task.notes}"
        } else {
            ""
        }
        val base = buildString {
            append("URGENT ESCALATION — MedDesk\n")
            append("Status Alert: $aging\n")
            append("Ticket: ${task.ticketId}\n")
            append("Task: ${task.title}\n")
            append("Department: ${task.department}\n")
            append("Priority: ${task.priorityEnum.label} | Current Status: ${task.statusEnum.label}\n")
            append("Original Due: $dueText")
            append(assigneeLine)
            append(notesLine)
            append("\n\nKindly prioritize and share an immediate update or completion confirmation.")
        }
        return appendSignature(base, userProfile)
    }

    fun buildPendingListMessage(
        tasks: List<TaskEntity>,
        filterLabel: String,
        userProfile: UserProfile? = null
    ): String {
        val openTasks = tasks.filter { it.statusEnum.isOpen }
        val base = buildString {
            append("MedDesk — Open/Pending Tasks ($filterLabel)\n")
            append("Generated: ${DateTimeUtils.formatDateTime(System.currentTimeMillis())}\n")
            append("Total Open: ${openTasks.size}\n\n")
            openTasks.forEachIndexed { index, task ->
                val due = task.dueAtMillis?.let { DateTimeUtils.formatDueSummary(task) } ?: "No due date"
                val assignee = if (task.assigneeName.isNotBlank()) " • ${task.assigneeName}" else ""
                append("${index + 1}. [${task.ticketId}] ${task.title}\n")
                append("   ${task.department} • ${task.priorityEnum.label} • ${task.statusEnum.label} • $due$assignee\n")
            }
        }.trim()
        return appendSignature(base, userProfile)
    }

    fun buildDirectoryFollowUpMessage(
        contactName: String,
        isPersonal: Boolean,
        userProfile: UserProfile? = null
    ): String {
        val base = if (isPersonal) {
            "Hello $contactName,"
        } else {
            "Hello $contactName, following up regarding hospital operations."
        }
        return appendSignature(base, userProfile)
    }

    private fun launchSafe(context: Context, intent: Intent, fallbackMsg: String) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, fallbackMsg, Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, fallbackMsg, Toast.LENGTH_SHORT).show()
        }
    }
}
