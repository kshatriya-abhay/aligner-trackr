package io.github.kshatriyaabhay.alignertrackr.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import io.github.kshatriyaabhay.alignertrackr.data.Report
import io.github.kshatriyaabhay.alignertrackr.data.formatDuration
import java.io.File
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Draws a [Report.Summary] as an A4 PDF and shares it. */
object ReportPdf {
  private const val W = 595 // A4 in PostScript points
  private const val H = 842
  private const val M = 48f // margin
  private const val ROW = 22f

  private val ink = Color.rgb(0x1B, 0x1B, 0x1F)
  private val muted = Color.rgb(0x5F, 0x5E, 0x66)
  private val brand = Color.rgb(0x45, 0x5A, 0x92)
  private val brandSoft = Color.rgb(0xDC, 0xE1, 0xFF)
  private val good = Color.rgb(0x2E, 0x7D, 0x32)
  private val warn = Color.rgb(0xBA, 0x1A, 0x1A)
  private val line = Color.rgb(0xE2, 0xE1, 0xEC)

  private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
  private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

  fun share(context: Context, summary: Report.Summary) {
    val file = write(context, summary)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.reports", file)
    val send = Intent(Intent.ACTION_SEND)
      .setType("application/pdf")
      .putExtra(Intent.EXTRA_STREAM, uri)
      .putExtra(Intent.EXTRA_SUBJECT, "Aligner wear report – ${summary.patient}")
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri) // lets the share sheet preview the file
    context.startActivity(Intent.createChooser(send, "Share wear report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  fun write(context: Context, s: Report.Summary): File {
    val dir = File(context.cacheDir, "reports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() } // only ever keep the latest report around
    val safeName = s.patient.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifEmpty { "patient" }
    val file = File(dir, "Aligner-wear-report-$safeName-${s.generatedOn}.pdf")
    val doc = PdfDocument()
    try {
      draw(doc, s)
      file.outputStream().use { doc.writeTo(it) }
    } finally {
      doc.close()
    }
    return file
  }

  private fun paint(size: Float, color: Int = ink, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textSize = size
      this.color = color
      typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
      textAlign = align
    }

  private fun draw(doc: PdfDocument, s: Report.Summary) {
    var pageNo = 1
    var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
    var c = page.canvas
    var y = M

    // Header band.
    c.drawRect(0f, 0f, W.toFloat(), 118f, Paint().apply { color = brand })
    c.drawText("Aligner wear report", M, 58f, paint(24f, Color.WHITE, bold = true))
    c.drawText(s.patient, M, 88f, paint(15f, Color.WHITE))
    c.drawText(
      "${s.days.first().date.format(dateFmt)} – ${s.days.last().date.format(dateFmt)}",
      W - M, 88f, paint(11f, Color.WHITE, align = Paint.Align.RIGHT),
    )
    y = 142f

    // When the aligners started and when tracking did: days before tracking aren't in the report.
    val since = s.journeySince
    val journey = since?.let {
      "Wearing aligners since ${it.format(dateFmt)} (day ${ChronoUnit.DAYS.between(it, s.generatedOn) + 1})."
    }
    val tracking = if (since == null || since.isBefore(s.trackingSince)) {
      "Tracked in Aligner Trackr since ${s.trackingSince.format(dateFmt)}" + if (since != null) "; earlier days aren't recorded." else "."
    } else null
    c.drawText(listOfNotNull(journey, tracking).joinToString(" "), M, y, paint(9.5f, muted))
    y = 162f

    // Summary tiles.
    val tileW = (W - 2 * M - 2 * 12f) / 3
    val tiles = listOf(
      "Daily goal" to "${formatDuration(s.goalMs)} worn",
      "Average worn" to (s.averageWornMs?.let { formatDuration(it) } ?: "–"),
      "Goal met" to if (s.fullDays > 0) "${s.daysMet} of ${s.fullDays} days" else "–",
    )
    tiles.forEachIndexed { i, (label, value) ->
      val x = M + i * (tileW + 12f)
      c.drawRoundRect(RectF(x, y, x + tileW, y + 64f), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandSoft })
      c.drawText(label, x + 14f, y + 24f, paint(10f, muted))
      c.drawText(value, x + 14f, y + 48f, paint(16f, ink, bold = true))
    }
    y += 64f + 36f

    // Chart: wear time per day on a 0–24 h axis, with the goal as a dashed line. Today shows
    // what's worn so far, over a light bar for what it reaches if they stay in until midnight.
    c.drawText("Wear time per day", M, y, paint(13f, ink, bold = true))
    y += 14f
    val chartTop = y
    val chartH = 150f
    val chartW = W - 2 * M
    val maxH = 24f
    fun yFor(hours: Float) = chartTop + chartH * (1 - (hours / maxH).coerceIn(0f, 1f))
    (0..24 step 6).forEach { h ->
      c.drawText("${h}h", M - 6f, yFor(h.toFloat()) + 3f, paint(7f, muted, align = Paint.Align.RIGHT))
      if (h != 0) c.drawLine(M, yFor(h.toFloat()), W - M, yFor(h.toFloat()), Paint().apply { color = line })
    }
    val n = s.days.size
    val slot = chartW / n
    val barW = minOf(slot * 0.62f, 36f)
    val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    val bottom = chartTop + chartH
    s.days.forEachIndexed { i, d ->
      val cx = M + slot * i + slot / 2
      if (d.partial) {
        bar.color = brandSoft
        c.drawRoundRect(RectF(cx - barW / 2, yFor(d.possibleMs / 3_600_000f), cx + barW / 2, bottom), 4f, 4f, bar)
      }
      bar.color = when (d.goalMet) {
        true -> brand
        false -> warn
        null -> Color.rgb(0x8C, 0x9A, 0xD0) // today, so far
      }
      val top = minOf(yFor(d.wornMs / 3_600_000f), bottom - 2f)
      c.drawRoundRect(RectF(cx - barW / 2, top, cx + barW / 2, bottom), 4f, 4f, bar)
      if (n <= 14 || i % 3 == 0 || i == n - 1) {
        c.drawText(d.date.dayOfMonth.toString(), cx, bottom + 14f, paint(8f, muted, align = Paint.Align.CENTER))
      }
    }
    val goalY = yFor(s.goalMs / 3_600_000f)
    c.drawLine(M, goalY, M + chartW, goalY, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = good
      strokeWidth = 1.2f
      pathEffect = android.graphics.DashPathEffect(floatArrayOf(5f, 4f), 0f)
    })
    c.drawText("goal", M + chartW + 4f, goalY - 1f, paint(7f, good))
    c.drawText(formatDuration(s.goalMs), M + chartW + 4f, goalY + 8f, paint(7f, good))
    c.drawLine(M, bottom, M + chartW, bottom, Paint().apply { color = line })
    if (s.days.lastOrNull()?.partial == true) {
      c.drawText("Today: worn so far, and in light, the most it can reach by midnight.", M, bottom + 28f, paint(8f, muted))
    }
    y = chartTop + chartH + 44f

    // Table: one row per day.
    fun tableHeader() {
      c.drawText("Date", M, y, paint(10f, muted, bold = true))
      c.drawText("Wear time", W - M - 120f, y, paint(10f, muted, bold = true, align = Paint.Align.RIGHT))
      c.drawText("Status", W - M, y, paint(10f, muted, bold = true, align = Paint.Align.RIGHT))
      y += 8f
      c.drawLine(M, y, W - M, y, Paint().apply { color = line })
      y += ROW - 6f
    }
    tableHeader()
    // Rows that fit above the footer, here and on a fresh page (which starts with the header).
    val lastRowY = H - 50f
    val fitsHere = ((lastRowY - y) / ROW).toInt() + 1
    val fitsLater = ((lastRowY - (M + 10f + ROW + 2f)) / ROW).toInt() + 1
    val sizes = Report.pageSizes(s.days.size, fitsHere, fitsLater)
    var onPage = 0
    var pageIndex = 0
    s.days.forEach { d ->
      if (onPage == sizes[pageIndex]) {
        footer(c, s, pageNo)
        doc.finishPage(page)
        pageNo++
        pageIndex++
        onPage = 0
        page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        c = page.canvas
        y = M + 10f
        tableHeader()
      }
      onPage++
      c.drawText(d.date.format(dayFmt), M, y, paint(11f))
      c.drawText(formatDuration(d.wornMs), W - M - 120f, y, paint(11f, ink, bold = true, align = Paint.Align.RIGHT))
      val (status, color) = when (d.goalMet) {
        true -> "Goal met" to good
        false -> "Below goal" to warn
        null -> "Today, so far" to muted
      }
      c.drawText(status, W - M, y, paint(11f, color, align = Paint.Align.RIGHT))
      c.drawLine(M, y + 7f, W - M, y + 7f, Paint().apply { this.color = line })
      y += ROW
    }
    footer(c, s, pageNo)
    doc.finishPage(page)
  }

  private fun footer(c: Canvas, s: Report.Summary, pageNo: Int) {
    c.drawText(
      "Wear time = the day's length minus the time the aligners were out. Generated by Aligner Trackr on ${s.generatedOn.format(dateFmt)}.",
      M, H - 28f, paint(8f, muted),
    )
    c.drawText("Page $pageNo", W - M, H - 28f, paint(8f, muted, align = Paint.Align.RIGHT))
  }
}
