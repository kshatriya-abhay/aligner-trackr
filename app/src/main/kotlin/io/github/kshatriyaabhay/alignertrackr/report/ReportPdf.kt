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

/** Draws a report as an A4 PDF (by period, or a page per aligner set) and shares it. */
object ReportPdf {
  private const val W = 595 // A4 in PostScript points
  private const val H = 842
  private const val M = 48f // margin
  private const val ROW = 22f
  private const val MAX_ROWS = 60 // days on one set page

  private val ink = Color.rgb(0x1B, 0x1B, 0x1F)
  private val muted = Color.rgb(0x5F, 0x5E, 0x66)
  private val brand = Color.rgb(0x45, 0x5A, 0x92)
  private val brandSoft = Color.rgb(0xDC, 0xE1, 0xFF)
  private val good = Color.rgb(0x2E, 0x7D, 0x32)
  private val warn = Color.rgb(0xBA, 0x1A, 0x1A)
  private val line = Color.rgb(0xE2, 0xE1, 0xEC)

  private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
  private val shortFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
  private val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

  /** The last days as one report, its table running over to more pages as needed. */
  fun share(context: Context, summary: Report.Summary) = share(context, summary) { draw(it, summary) }

  /** A page per set: see [Report.bySet]. */
  fun share(context: Context, pages: List<Report.SetPage>) = share(context, pages.first().summary) { drawSets(it, pages) }

  private fun share(context: Context, summary: Report.Summary, draw: (PdfDocument) -> Unit) {
    val file = write(context, summary, draw)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.reports", file)
    val send = Intent(Intent.ACTION_SEND)
      .setType("application/pdf")
      .putExtra(Intent.EXTRA_STREAM, uri)
      .putExtra(Intent.EXTRA_SUBJECT, "Aligner wear report – ${summary.patient}")
      .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri) // lets the share sheet preview the file
    context.startActivity(Intent.createChooser(send, "Share wear report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  private fun write(context: Context, s: Report.Summary, draw: (PdfDocument) -> Unit): File {
    val dir = File(context.cacheDir, "reports").apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() } // only ever keep the latest report around
    val safeName = s.patient.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').ifEmpty { "patient" }
    val file = File(dir, "Aligner-wear-report-$safeName-${s.generatedOn}.pdf")
    val doc = PdfDocument()
    try {
      draw(doc)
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
    var y = drawTop(c, s, s.days, "Aligner wear report", s.patient, "Average worn")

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
      val (status, color) = status(d)
      c.drawText(status, W - M, y, paint(11f, color, align = Paint.Align.RIGHT))
      c.drawLine(M, y + 7f, W - M, y + 7f, Paint().apply { this.color = line })
      y += ROW
    }
    footer(c, s, pageNo)
    doc.finishPage(page)
  }

  /** The header, start dates and summary tiles. Returns where the chart goes. */
  private fun drawHeader(c: Canvas, s: Report.Summary, days: List<Report.Day>, title: String, subtitle: String, averageLabel: String): Float {
    // Header band.
    c.drawRect(0f, 0f, W.toFloat(), 118f, Paint().apply { color = brand })
    c.drawText(title, M, 58f, paint(24f, Color.WHITE, bold = true))
    c.drawText(subtitle, M, 88f, paint(15f, Color.WHITE))
    c.drawText(
      "${days.first().date.format(dateFmt)} – ${days.last().date.format(dateFmt)}",
      W - M, 88f, paint(11f, Color.WHITE, align = Paint.Align.RIGHT),
    )
    var y = 142f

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
      averageLabel to (s.averageWornMs?.let { formatDuration(it) } ?: "–"),
      "Goal met" to if (s.fullDays > 0) "${s.daysMet} of ${s.fullDays} days" else "–",
    )
    tiles.forEachIndexed { i, (label, value) ->
      val x = M + i * (tileW + 12f)
      c.drawRoundRect(RectF(x, y, x + tileW, y + 64f), 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brandSoft })
      c.drawText(label, x + 14f, y + 24f, paint(10f, muted))
      c.drawText(value, x + 14f, y + 48f, paint(16f, ink, bold = true))
    }
    return y + 64f + 36f
  }

  /** Everything above the table: the header, and a chart of [days]. Returns where the table goes. */
  private fun drawTop(c: Canvas, s: Report.Summary, days: List<Report.Day>, title: String, subtitle: String, averageLabel: String): Float {
    var y = drawHeader(c, s, days, title, subtitle, averageLabel)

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
    val n = days.size
    val slot = chartW / n
    val barW = minOf(slot * 0.62f, 36f)
    val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    val bottom = chartTop + chartH
    days.forEachIndexed { i, d ->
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
      if (n <= 14 || i % (n / 10 + 1) == 0) {
        c.drawText(d.date.dayOfMonth.toString(), cx, bottom + 14f, paint(8f, muted, align = Paint.Align.CENTER))
      }
    }
    val goalY = yFor(s.goalMs / 3_600_000f)
    goalLine(c, s, goalY)
    c.drawLine(M, bottom, M + chartW, bottom, Paint().apply { color = line })
    if (days.last().partial) {
      c.drawText("Today: worn so far, and in light, the most it can reach by midnight.", M, bottom + 28f, paint(8f, muted))
    }
    return chartTop + chartH + 44f
  }

  /**
   * All sets on one page, as cricket's Manhattan chart shows overs: a bar per set for its average
   * wear time, with a red dot above it for each day below the goal, like a wicket.
   */
  private fun drawSummary(doc: PdfDocument, pages: List<Report.SetPage>) {
    val s = Report.overall(pages)
    val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, 1).create())
    val c = page.canvas
    var y = drawHeader(c, s, s.days, "Summary", "${s.patient} · Aligner wear report", "Average worn")
    val red = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = warn }
    c.drawText("Average wear time per set", M, y, paint(13f, ink, bold = true))
    val legend = "a day below the goal"
    val legendPaint = paint(9f, muted, align = Paint.Align.RIGHT)
    c.drawText(legend, W - M, y, legendPaint)
    c.drawCircle(W - M - legendPaint.measureText(legend) - 8f, y - 3f, 3f, red)

    // Room for the tallest stack of dots over a full bar.
    val slot = (W - 2 * M) / pages.size
    val radius = minOf(3.5f, slot * 0.3f)
    val most = pages.maxOf { it.summary.daysMissed }
    val pitch = minOf(radius * 2 + 2f, 90f / most.coerceAtLeast(1))
    val chartH = 150f
    val top = y + 16f + most * pitch
    val bottom = top + chartH
    fun yFor(ms: Long) = bottom - chartH * (ms / Report.DAY_MS.toFloat()).coerceIn(0f, 1f)
    val rule = Paint().apply { color = line }
    (0..24 step 6).forEach { h ->
      val hy = yFor(h * 3_600_000L)
      c.drawText("${h}h", M - 6f, hy + 3f, paint(7f, muted, align = Paint.Align.RIGHT))
      c.drawLine(M, hy, W - M, hy, rule)
    }
    val barW = minOf(slot * 0.5f, 26f)
    val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = brand }
    val every = pages.size / 25 + 1
    pages.forEachIndexed { i, p ->
      val cx = M + slot * i + slot / 2
      p.summary.averageWornMs?.let { c.drawRoundRect(RectF(cx - barW / 2, yFor(it), cx + barW / 2, bottom), minOf(4f, barW / 3), minOf(4f, barW / 3), bar) }
      if (i % every == 0) c.drawText(p.set?.number?.toString() ?: "–", cx, bottom + 14f, paint(8f, muted, align = Paint.Align.CENTER))
    }
    val goalY = yFor(s.goalMs)
    goalLine(c, s, goalY)
    pages.forEachIndexed { i, p ->
      val from = yFor(p.summary.averageWornMs ?: 0L) - radius - 2f
      repeat(p.summary.daysMissed) { n -> c.drawCircle(M + slot * i + slot / 2, from - n * pitch, radius, red) }
    }
    y = bottom + 44f

    // The same in numbers. Dates only fit while it's one column.
    val columns = when {
      pages.size <= 14 -> 1
      pages.size <= 40 -> 2
      else -> 3
    }
    val rows = (pages.size + columns - 1) / columns
    val gap = 24f
    val w = (W - 2 * M - gap * (columns - 1)) / columns
    val size = if (columns == 3) 8.5f else 11f
    val rowH = minOf(ROW, (H - 50f - y - 24f) / (rows - 1).coerceAtLeast(1))
    pages.chunked(rows).forEachIndexed { col, part ->
      val x = M + col * (w + gap)
      val average = x + w - if (columns == 1) 120f else size * 5.6f
      val head = paint(size - 1f, muted, bold = true)
      val headRight = paint(size - 1f, muted, bold = true, align = Paint.Align.RIGHT)
      c.drawText("Set", x, y, head)
      if (columns == 1) c.drawText("Dates", x + 100f, y, head)
      c.drawText("Average", average, y, headRight)
      c.drawText("Goal met", x + w, y, headRight)
      c.drawLine(x, y + 8f, x + w, y + 8f, rule)
      part.forEachIndexed { i, p ->
        val ry = y + 24f + i * rowH
        val d = p.summary
        c.drawText(p.title, x, ry, paint(size))
        if (columns == 1) c.drawText("${d.days.first().date.format(shortFmt)} – ${d.days.last().date.format(shortFmt)}", x + 100f, ry, paint(size, muted))
        c.drawText(d.averageWornMs?.let { formatDuration(it) } ?: "–", average, ry, paint(size, if ((d.averageWornMs ?: d.goalMs) < d.goalMs) warn else ink, bold = true, align = Paint.Align.RIGHT))
        c.drawText(
          if (d.fullDays == 0) "–" else "${d.daysMet} of ${d.fullDays}" + if (columns == 1) " days" else "",
          x + w, ry, paint(size, if (d.fullDays == 0 || d.daysMissed > 0) ink else good, align = Paint.Align.RIGHT),
        )
        c.drawLine(x, ry + rowH / 3, x + w, ry + rowH / 3, rule)
      }
    }
    footer(c, s, 1)
    doc.finishPage(page)
  }

  private fun goalLine(c: Canvas, s: Report.Summary, y: Float) {
    c.drawLine(M, y, W - M, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
      color = good
      strokeWidth = 1.2f
      pathEffect = android.graphics.DashPathEffect(floatArrayOf(5f, 4f), 0f)
    })
    c.drawText("goal", W - M + 4f, y - 1f, paint(7f, good))
    c.drawText(formatDuration(s.goalMs), W - M + 4f, y + 8f, paint(7f, good))
  }

  /** A summary of all sets if there's more than one, then each on its own page. A stretch too long for one (over [MAX_ROWS] days) goes on to the next. */
  private fun drawSets(doc: PdfDocument, pages: List<Report.SetPage>) {
    var pageNo = 1
    if (pages.size > 1) {
      drawSummary(doc, pages)
      pageNo++
    }
    pages.forEach { p ->
      val s = p.summary
      val today = s.generatedOn
      val set = p.set
      val progress = when {
        set == null -> null
        set.end.isBefore(today) -> "${set.days} ${if (set.days == 1) "day" else "days"}"
        else -> "day ${ChronoUnit.DAYS.between(set.start, today) + 1} of ${set.days}"
      }
      val average = if (set != null) "Set ${set.number} average" else "Average worn"
      s.days.chunked(MAX_ROWS).forEach { days ->
        val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        val c = page.canvas
        val y = drawTop(c, s, days, listOfNotNull(p.title, progress).joinToString(" · "), "${s.patient} · Aligner wear report", average)
        compactTable(c, days, y)
        footer(c, s, pageNo)
        doc.finishPage(page)
        pageNo++
      }
    }
  }

  /** The days in one, two or three columns, so up to [MAX_ROWS] fit under the chart. */
  private fun compactTable(c: Canvas, days: List<Report.Day>, top: Float) {
    val columns = when {
      days.size <= 14 -> 1
      days.size <= 28 -> 2
      else -> 3
    }
    val rows = (days.size + columns - 1) / columns
    val gap = 24f
    val w = (W - 2 * M - gap * (columns - 1)) / columns
    val size = if (columns == 3) 8.5f else 11f
    val rule = Paint().apply { color = line }
    val firstRow = top + 24f
    val rowH = minOf(ROW, (H - 50f - firstRow) / (rows - 1).coerceAtLeast(1))
    days.chunked(rows).forEachIndexed { col, part ->
      val x = M + col * (w + gap)
      val worn = x + w - if (columns == 1) 120f else size * 5.6f
      c.drawText("Date", x, top, paint(size - 1f, muted, bold = true))
      c.drawText("Wear time", worn, top, paint(size - 1f, muted, bold = true, align = Paint.Align.RIGHT))
      c.drawText("Status", x + w, top, paint(size - 1f, muted, bold = true, align = Paint.Align.RIGHT))
      c.drawLine(x, top + 8f, x + w, top + 8f, rule)
      part.forEachIndexed { i, d ->
        val y = firstRow + i * rowH
        val (status, color) = status(d, short = columns > 1)
        c.drawText(d.date.format(dayFmt), x, y, paint(size))
        c.drawText(formatDuration(d.wornMs), worn, y, paint(size, ink, bold = true, align = Paint.Align.RIGHT))
        c.drawText(status, x + w, y, paint(size, color, align = Paint.Align.RIGHT))
        c.drawLine(x, y + rowH / 3, x + w, y + rowH / 3, rule)
      }
    }
  }

  private fun status(d: Report.Day, short: Boolean = false): Pair<String, Int> = when (d.goalMet) {
    true -> (if (short) "Met" else "Goal met") to good
    false -> (if (short) "Below" else "Below goal") to warn
    null -> (if (short) "So far" else "Today, so far") to muted
  }

  private fun footer(c: Canvas, s: Report.Summary, pageNo: Int) {
    c.drawText(
      "Wear time = the day's length minus the time the aligners were out. Generated by Aligner Trackr on ${s.generatedOn.format(dateFmt)}.",
      M, H - 28f, paint(8f, muted),
    )
    c.drawText("Page $pageNo", W - M, H - 28f, paint(8f, muted, align = Paint.Align.RIGHT))
  }
}
