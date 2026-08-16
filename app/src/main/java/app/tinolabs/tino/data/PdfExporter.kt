package app.tinolabs.tino.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Writes the Unknown messages into one PDF in the phone's Downloads folder,
 * using Android's built-in PDF writer — generated fully on-device.
 */
object PdfExporter {

    private const val PAGE_W = 595  // A4 @72dpi
    private const val PAGE_H = 842
    private const val MARGIN = 40f
    private const val LINE_H = 14f

    fun exportUnknown(context: Context, messages: List<TransactionEntity>): String {
        val doc = PdfDocument()
        val body = Paint().apply { textSize = 10f; typeface = Typeface.MONOSPACE }
        val head = Paint().apply { textSize = 10f; typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
        val title = Paint().apply { textSize = 14f; typeface = Typeface.DEFAULT_BOLD }

        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
        var y = MARGIN + 10f

        fun newLine(paint: Paint, text: String) {
            if (y > PAGE_H - MARGIN) {
                doc.finishPage(page)
                pageNo++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNo).create())
                y = MARGIN + 10f
            }
            page.canvas.drawText(text, MARGIN, y, paint)
            y += LINE_H
        }

        val today = LocalDate.now()
        newLine(title, "Tino - Unknown bank messages (${messages.size})")
        newLine(body, "Exported $today. Paste this file's text to Claude to get new parser rules.")
        y += LINE_H

        val dateFmt = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", Locale.ENGLISH)
        messages.forEachIndexed { i, m ->
            val date = Instant.ofEpochMilli(m.txDateMillis)
                .atZone(ZoneId.systemDefault()).toLocalDateTime().format(dateFmt)
            newLine(head, "--- Message ${i + 1} | $date | sender: ${m.sender} ---")
            // wrap each body line at ~85 chars so nothing is cut off
            m.body.lines().forEach { raw ->
                var line = raw
                while (line.length > 85) {
                    newLine(body, line.take(85)); line = line.drop(85)
                }
                newLine(body, line)
            }
            y += LINE_H / 2
        }
        doc.finishPage(page)

        val fileName = "Tino_unknown_$today.pdf"
        val location: String = if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create $fileName in Downloads")
            context.contentResolver.openOutputStream(uri)!!.use { doc.writeTo(it) }
            "Downloads/$fileName"
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
            val f = File(dir, fileName)
            f.outputStream().use { doc.writeTo(it) }
            f.absolutePath
        }
        doc.close()
        return location
    }
}
