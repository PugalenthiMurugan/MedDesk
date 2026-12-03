package com.example.util

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import com.example.data.local.FollowUpNoteEntity
import com.example.data.local.TaskEntity
import com.example.data.model.Workspace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class EmbeddedThumbnail(
    val jpegBytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int
)

data class SavedExcelResult(
    val uri: Uri,
    val displayName: String,
    val folderLabel: String
)

private data class EmbeddedImagePlacement(
    val imageIndex: Int,
    val rowZeroBased: Int,
    val colZeroBased: Int,
    val thumbnail: EmbeddedThumbnail
)

object ExcelExporter {

    const val XLSX_MIME_TYPE =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private const val MAX_THUMB_WIDTH_PX = 320
    private const val THUMB_JPEG_QUALITY = 75
    private const val IMAGE_ROW_HEIGHT_PT = 95
    private const val CELL_MARGIN_EMU = 38_100L
    private const val MAX_IMAGE_BOX_W_EMU = 1_120_000L
    private const val MAX_IMAGE_BOX_H_EMU = 1_120_000L

    val COLUMN_HEADERS: List<String> = listOf(
        "Ticket ID",
        "Workspace",
        "Title",
        "Description",
        "Department / Category",
        "Priority",
        "Status",
        "Ownership",
        "Assignee Name",
        "Assignee Phone",
        "Assignee Email",
        "Created Date & Time",
        "Due Date & Time",
        "Completed Date & Time",
        "Follow-up Notes",
        "Image 1",
        "Image 1 Description",
        "Image 2",
        "Image 2 Description",
        "Image 3",
        "Image 3 Description"
    )

    private val COLUMN_WIDTHS: List<Int> = listOf(
        13, // Ticket ID
        14, // Workspace
        28, // Title
        36, // Description
        20, // Department / Category
        12, // Priority
        14, // Status
        13, // Ownership
        20, // Assignee Name
        16, // Assignee Phone
        24, // Assignee Email
        21, // Created Date & Time
        21, // Due Date & Time
        21, // Completed Date & Time
        38, // Follow-up Notes
        18, // Image 1
        24, // Image 1 Description
        18, // Image 2
        24, // Image 2 Description
        18, // Image 3
        24  // Image 3 Description
    )

    private val IMAGE_COLUMN_INDICES = intArrayOf(15, 17, 19)

    fun defaultSingleTaskFileName(
        task: TaskEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val cleanTicket = task.ticketId
            .replace(Regex("[^A-Za-z0-9]"), "")
            .ifBlank { "TASK" }
        val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMillis))
        return "MedDesk_${cleanTicket}_$stamp.xlsx"
    }

    fun defaultMultiTaskFileName(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
        return "MedDesk_Tasks_$stamp.xlsx"
    }

    suspend fun saveXlsxToDownloads(
        context: Context,
        tasks: List<TaskEntity>,
        notesByTaskId: Map<Long, List<FollowUpNoteEntity>>,
        personalWorkspaceName: String,
        fileName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<SavedExcelResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                throw IllegalStateException("MediaStore Downloads requires Android 10 or higher.")
            }
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, XLSX_MIME_TYPE)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/MedDesk")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create Excel file in Downloads.")
            try {
                val out = resolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Unable to open Downloads output stream.")
                out.use { stream ->
                    writeXlsxToStream(
                        tasks = tasks,
                        notesByTaskId = notesByTaskId,
                        personalWorkspaceName = personalWorkspaceName,
                        outputStream = stream,
                        nowMillis = nowMillis
                    )
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw t
            }
            SavedExcelResult(
                uri = uri,
                displayName = fileName,
                folderLabel = "Downloads/MedDesk"
            )
        }
    }

    suspend fun writeXlsxToUri(
        context: Context,
        uri: Uri,
        tasks: List<TaskEntity>,
        notesByTaskId: Map<Long, List<FollowUpNoteEntity>>,
        personalWorkspaceName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Unable to open destination file.")
            out.use { stream ->
                writeXlsxToStream(
                    tasks = tasks,
                    notesByTaskId = notesByTaskId,
                    personalWorkspaceName = personalWorkspaceName,
                    outputStream = stream,
                    nowMillis = nowMillis
                )
            }
        }
    }

    fun openXlsxUri(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, XLSX_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                "No spreadsheet viewer app installed on this device.",
                Toast.LENGTH_SHORT
            ).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Could not open Excel file.", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareXlsxUri(context: Context, uri: Uri, subject: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = XLSX_MIME_TYPE
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, subject)
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app available to share Excel file.", Toast.LENGTH_SHORT).show()
        } catch (_: Exception) {
            Toast.makeText(context, "Could not share Excel file.", Toast.LENGTH_SHORT).show()
        }
    }

    fun writeXlsxToStream(
        tasks: List<TaskEntity>,
        notesByTaskId: Map<Long, List<FollowUpNoteEntity>>,
        personalWorkspaceName: String,
        outputStream: OutputStream,
        nowMillis: Long = System.currentTimeMillis(),
        thumbnailLoader: (String) -> EmbeddedThumbnail? = ::decodeScaledThumbnail
    ) {
        val placements = mutableListOf<EmbeddedImagePlacement>()
        val rowsWithImages = mutableSetOf<Int>()

        tasks.forEachIndexed { taskIdx, task ->
            val sheetRowZeroBased = taskIdx + 1
            val attachments = task.photoAttachments.take(PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK)
            attachments.forEachIndexed { slotIdx, attachment ->
                if (slotIdx in IMAGE_COLUMN_INDICES.indices) {
                    val thumb = runCatching { thumbnailLoader(attachment.path) }.getOrNull()
                    if (thumb != null && thumb.jpegBytes.isNotEmpty()) {
                        placements.add(
                            EmbeddedImagePlacement(
                                imageIndex = placements.size + 1,
                                rowZeroBased = sheetRowZeroBased,
                                colZeroBased = IMAGE_COLUMN_INDICES[slotIdx],
                                thumbnail = thumb
                            )
                        )
                        rowsWithImages.add(sheetRowZeroBased)
                    }
                }
            }
        }

        val hasImages = placements.isNotEmpty()
        val sheetXml = buildSheet1Xml(
            tasks = tasks,
            notesByTaskId = notesByTaskId,
            personalWorkspaceName = personalWorkspaceName,
            rowsWithImages = rowsWithImages,
            hasImages = hasImages,
            nowMillis = nowMillis
        )

        ZipOutputStream(outputStream).use { zip ->
            writeZipTextEntry(zip, "[Content_Types].xml", buildContentTypesXml(hasImages))
            writeZipTextEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeZipTextEntry(zip, "xl/workbook.xml", buildWorkbookXml())
            writeZipTextEntry(zip, "xl/_rels/workbook.xml.rels", buildWorkbookRelsXml())
            writeZipTextEntry(zip, "xl/styles.xml", buildStylesXml())
            writeZipTextEntry(zip, "xl/worksheets/sheet1.xml", sheetXml)

            if (hasImages) {
                writeZipTextEntry(zip, "xl/worksheets/_rels/sheet1.xml.rels", buildSheetRelsXml())
                writeZipTextEntry(zip, "xl/drawings/drawing1.xml", buildDrawingXml(placements))
                writeZipTextEntry(zip, "xl/drawings/_rels/drawing1.xml.rels", buildDrawingRelsXml(placements))
                placements.forEach { placement ->
                    writeZipBytesEntry(
                        zip,
                        "xl/media/image${placement.imageIndex}.jpg",
                        placement.thumbnail.jpegBytes
                    )
                }
            }
            zip.finish()
        }
    }

    private fun writeZipTextEntry(zip: ZipOutputStream, entryName: String, content: String) {
        writeZipBytesEntry(zip, entryName, content.toByteArray(Charsets.UTF_8))
    }

    private fun writeZipBytesEntry(zip: ZipOutputStream, entryName: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun buildContentTypesXml(hasImages: Boolean): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        if (hasImages) {
            append("<Default Extension=\"jpg\" ContentType=\"image/jpeg\"/>")
        }
        append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
        append("<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
        append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
        if (hasImages) {
            append("<Override PartName=\"/xl/drawings/drawing1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.drawing+xml\"/>")
        }
        append("</Types>")
    }

    private fun buildRootRelsXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>")
        append("</Relationships>")
    }

    private fun buildWorkbookXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
        append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")
        append("<sheets>")
        append("<sheet name=\"MedDesk Tasks\" sheetId=\"1\" r:id=\"rId1\"/>")
        append("</sheets>")
        append("</workbook>")
    }

    private fun buildWorkbookRelsXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>")
        append("<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
        append("</Relationships>")
    }

    private fun buildStylesXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        append("<fonts count=\"2\">")
        append("<font><sz val=\"11\"/><name val=\"Calibri\"/><color rgb=\"FF0F172A\"/></font>")
        append("<font><b/><sz val=\"11\"/><name val=\"Calibri\"/><color rgb=\"FF0F4C46\"/></font>")
        append("</fonts>")
        append("<fills count=\"3\">")
        append("<fill><patternFill patternType=\"none\"/></fill>")
        append("<fill><patternFill patternType=\"gray125\"/></fill>")
        append("<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFD9EFEA\"/></patternFill></fill>")
        append("</fills>")
        append("<borders count=\"2\">")
        append("<border><left/><right/><top/><bottom/><diagonal/></border>")
        append("<border>")
        append("<left style=\"thin\"><color rgb=\"FFCBD5E1\"/></left>")
        append("<right style=\"thin\"><color rgb=\"FFCBD5E1\"/></right>")
        append("<top style=\"thin\"><color rgb=\"FFCBD5E1\"/></top>")
        append("<bottom style=\"thin\"><color rgb=\"FFCBD5E1\"/></bottom>")
        append("<diagonal/>")
        append("</border>")
        append("</borders>")
        append("<cellStyleXfs count=\"1\">")
        append("<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/>")
        append("</cellStyleXfs>")
        append("<cellXfs count=\"3\">")
        // 0: default top-aligned
        append("<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\">")
        append("<alignment vertical=\"top\"/>")
        append("</xf>")
        // 1: bold header with subtle teal fill
        append("<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\">")
        append("<alignment horizontal=\"left\" vertical=\"center\" wrapText=\"1\"/>")
        append("</xf>")
        // 2: wrapped text top-aligned
        append("<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\">")
        append("<alignment vertical=\"top\" wrapText=\"1\"/>")
        append("</xf>")
        append("</cellXfs>")
        append("<cellStyles count=\"1\">")
        append("<cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/>")
        append("</cellStyles>")
        append("</styleSheet>")
    }

    private fun buildSheet1Xml(
        tasks: List<TaskEntity>,
        notesByTaskId: Map<Long, List<FollowUpNoteEntity>>,
        personalWorkspaceName: String,
        rowsWithImages: Set<Int>,
        hasImages: Boolean,
        nowMillis: Long
    ): String = buildString(4096) {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" ")
        append("xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">")

        append("<sheetViews><sheetView workbookViewId=\"0\">")
        append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
        append("</sheetView></sheetViews>")
        append("<sheetFormatPr defaultRowHeight=\"18\"/>")

        append("<cols>")
        COLUMN_WIDTHS.forEachIndexed { idx, width ->
            val col1 = idx + 1
            append("<col min=\"$col1\" max=\"$col1\" width=\"$width\" customWidth=\"1\"/>")
        }
        append("</cols>")

        append("<sheetData>")
        // Row 1: Header
        append("<row r=\"1\" ht=\"26\" customHeight=\"1\">")
        COLUMN_HEADERS.forEachIndexed { colIdx, header ->
            appendInlineStrCell(
                colZeroBased = colIdx,
                rowOneBased = 1,
                styleIndex = 1,
                value = header
            )
        }
        append("</row>")

        // Task Rows
        tasks.forEachIndexed { taskIdx, task ->
            val rowZeroBased = taskIdx + 1
            val rowOneBased = taskIdx + 2
            val hasRowImages = rowZeroBased in rowsWithImages
            if (hasRowImages) {
                append("<row r=\"$rowOneBased\" ht=\"$IMAGE_ROW_HEIGHT_PT\" customHeight=\"1\">")
            } else {
                append("<row r=\"$rowOneBased\">")
            }

            val values = buildTaskRowValues(
                task = task,
                notes = notesByTaskId[task.id].orEmpty(),
                personalWorkspaceName = personalWorkspaceName,
                nowMillis = nowMillis
            )

            values.forEachIndexed { colIdx, cellValue ->
                val style = when (colIdx) {
                    3, 14, 16, 18, 20 -> 2 // Description, Follow-up Notes, Image Descriptions -> wrapText
                    else -> 0
                }
                appendInlineStrCell(
                    colZeroBased = colIdx,
                    rowOneBased = rowOneBased,
                    styleIndex = style,
                    value = cellValue
                )
            }
            append("</row>")
        }

        append("</sheetData>")
        if (hasImages) {
            append("<drawing r:id=\"rId1\"/>")
        }
        append("</worksheet>")
    }

    private fun buildTaskRowValues(
        task: TaskEntity,
        notes: List<FollowUpNoteEntity>,
        personalWorkspaceName: String,
        @Suppress("UNUSED_PARAMETER") nowMillis: Long
    ): List<String> {
        val workspaceName = if (task.workspaceEnum == Workspace.PERSONAL) {
            personalWorkspaceName.ifBlank { "MyDesk" }
        } else {
            "MedDesk"
        }

        val createdText = DateTimeUtils.formatDateTime(task.createdAtMillis)
        val dueText = task.dueAtMillis?.let { DateTimeUtils.formatDateTime(it) }.orEmpty()
        val completedText = task.completedAtMillis?.let { DateTimeUtils.formatDateTime(it) }.orEmpty()

        val sortedNotes = notes.sortedBy { it.createdAtMillis }
        val notesText = sortedNotes.joinToString("\n") { entry ->
            "[${DateTimeUtils.formatDateTime(entry.createdAtMillis)}] ${entry.note.trim()}"
        }

        val attachments = task.photoAttachments.take(PhotoAttachmentUtils.MAX_PHOTOS_PER_TASK)
        val img1Desc = attachments.getOrNull(0)?.caption.orEmpty()
        val img2Desc = attachments.getOrNull(1)?.caption.orEmpty()
        val img3Desc = attachments.getOrNull(2)?.caption.orEmpty()

        return listOf(
            task.ticketId,
            workspaceName,
            task.title,
            task.notes,
            task.department,
            task.priorityEnum.label,
            task.statusEnum.label,
            task.ownershipEnum.label,
            task.assigneeName,
            task.assigneePhone,
            task.assigneeEmail,
            createdText,
            dueText,
            completedText,
            notesText,
            "", // Image 1 cell reserved for embedded picture
            img1Desc,
            "", // Image 2 cell reserved for embedded picture
            img2Desc,
            "", // Image 3 cell reserved for embedded picture
            img3Desc
        )
    }

    private fun StringBuilder.appendInlineStrCell(
        colZeroBased: Int,
        rowOneBased: Int,
        styleIndex: Int,
        value: String
    ) {
        val ref = "${columnLetter(colZeroBased)}$rowOneBased"
        val escaped = escapeXmlText(value)
        append("<c r=\"$ref\" s=\"$styleIndex\" t=\"inlineStr\"><is><t xml:space=\"preserve\">$escaped</t></is></c>")
    }

    private fun buildSheetRelsXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        append("<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing\" Target=\"../drawings/drawing1.xml\"/>")
        append("</Relationships>")
    }

    private fun buildDrawingRelsXml(placements: List<EmbeddedImagePlacement>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
        placements.forEach { placement ->
            val idx = placement.imageIndex
            append("<Relationship Id=\"rId$idx\" ")
            append("Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" ")
            append("Target=\"../media/image$idx.jpg\"/>")
        }
        append("</Relationships>")
    }

    private fun buildDrawingXml(placements: List<EmbeddedImagePlacement>): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<xdr:wsDr xmlns:xdr=\"http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing\" ")
        append("xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\">")

        placements.forEach { placement ->
            val idx = placement.imageIndex
            val (fitW, fitH) = fitAspectEmu(
                widthPx = placement.thumbnail.widthPx,
                heightPx = placement.thumbnail.heightPx
            )
            val col = placement.colZeroBased
            val row = placement.rowZeroBased
            val toColOff = CELL_MARGIN_EMU + fitW
            val toRowOff = CELL_MARGIN_EMU + fitH

            append("<xdr:twoCellAnchor editAs=\"oneCell\">")
            append("<xdr:from>")
            append("<xdr:col>$col</xdr:col><xdr:colOff>$CELL_MARGIN_EMU</xdr:colOff>")
            append("<xdr:row>$row</xdr:row><xdr:rowOff>$CELL_MARGIN_EMU</xdr:rowOff>")
            append("</xdr:from>")
            append("<xdr:to>")
            append("<xdr:col>$col</xdr:col><xdr:colOff>$toColOff</xdr:colOff>")
            append("<xdr:row>$row</xdr:row><xdr:rowOff>$toRowOff</xdr:rowOff>")
            append("</xdr:to>")
            append("<xdr:pic>")
            append("<xdr:nvPicPr>")
            append("<xdr:cNvPr id=\"$idx\" name=\"Picture $idx\"/>")
            append("<xdr:cNvPicPr><a:picLocks noChangeAspect=\"1\"/></xdr:cNvPicPr>")
            append("</xdr:nvPicPr>")
            append("<xdr:blipFill>")
            append("<a:blip xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" r:embed=\"rId$idx\"/>")
            append("<a:stretch><a:fillRect/></a:stretch>")
            append("</xdr:blipFill>")
            append("<xdr:spPr>")
            append("<a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$fitW\" cy=\"$fitH\"/></a:xfrm>")
            append("<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>")
            append("</xdr:spPr>")
            append("</xdr:pic>")
            append("<xdr:clientData/>")
            append("</xdr:twoCellAnchor>")
        }

        append("</xdr:wsDr>")
    }

    private fun fitAspectEmu(widthPx: Int, heightPx: Int): Pair<Long, Long> {
        val w = widthPx.coerceAtLeast(1).toDouble()
        val h = heightPx.coerceAtLeast(1).toDouble()
        val scale = minOf(MAX_IMAGE_BOX_W_EMU.toDouble() / w, MAX_IMAGE_BOX_H_EMU.toDouble() / h)
        val fitW = (w * scale).toLong().coerceAtLeast(100_000L)
        val fitH = (h * scale).toLong().coerceAtLeast(100_000L)
        return fitW to fitH
    }

    fun columnLetter(colZeroBased: Int): String {
        var index = colZeroBased
        val sb = StringBuilder()
        while (index >= 0) {
            sb.append(('A' + (index % 26)))
            index = (index / 26) - 1
        }
        return sb.reverse().toString()
    }

    fun escapeXmlText(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length + 16)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            val code = ch.code
            // Strip illegal XML 1.0 control characters (allow 0x09, 0x0A, 0x0D, >= 0x20 except FFFE/FFFF)
            if (code == 0xFFFE || code == 0xFFFF || (code < 0x20 && code != 0x09 && code != 0x0A && code != 0x0D)) {
                i++
                continue
            }
            if (Character.isHighSurrogate(ch)) {
                if (i + 1 < raw.length && Character.isLowSurrogate(raw[i + 1])) {
                    sb.append(ch).append(raw[i + 1])
                    i += 2
                    continue
                }
                i++
                continue
            }
            if (Character.isLowSurrogate(ch)) {
                i++
                continue
            }
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    private fun decodeScaledThumbnail(path: String): EmbeddedThumbnail? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return null

        var decoded: Bitmap? = null
        var scaled: Bitmap? = null
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > MAX_THUMB_WIDTH_PX * 2) {
                sampleSize *= 2
            }
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOptions) ?: return null

            val targetBitmap = if (decoded.width > MAX_THUMB_WIDTH_PX) {
                val ratio = MAX_THUMB_WIDTH_PX.toFloat() / decoded.width.toFloat()
                val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, MAX_THUMB_WIDTH_PX, targetH, true).also {
                    scaled = it
                }
            } else {
                decoded
            }

            val baos = ByteArrayOutputStream()
            val ok = targetBitmap.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, baos)
            if (!ok) return null
            EmbeddedThumbnail(
                jpegBytes = baos.toByteArray(),
                widthPx = targetBitmap.width,
                heightPx = targetBitmap.height
            )
        } catch (_: OutOfMemoryError) {
            null
        } catch (_: Exception) {
            null
        } finally {
            scaled?.let { s ->
                if (s !== decoded) {
                    runCatching { s.recycle() }
                }
            }
            runCatching { decoded?.recycle() }
        }
    }
}
