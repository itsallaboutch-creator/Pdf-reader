package com.pdfly.editor

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import java.io.File
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {
    private lateinit var pdfView: PdfPageView
    private lateinit var pageLabel: TextView
    private lateinit var emptyHint: TextView
    private var sourceUri: Uri? = null
    private var pfd: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var pageIndex = 0
    private var pageCount = 0
    private val marksByPage = mutableMapOf<Int, MutableList<Mark>>()

    private val openPdf = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); loadPdf(uri) }
    }
    private val savePdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri -> if (uri != null) exportPdf(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        PDFBoxResourceLoader.init(applicationContext)
        pdfView = findViewById(R.id.pdfView); pageLabel = findViewById(R.id.pageLabel); emptyHint = findViewById(R.id.emptyHint)
        findViewById<Button>(R.id.openBtn).setOnClickListener { openPdf.launch(arrayOf("application/pdf")) }
        findViewById<Button>(R.id.textBtn).setOnClickListener { addText() }
        findViewById<Button>(R.id.highlightBtn).setOnClickListener { setMode(ToolMode.HIGHLIGHT, "Drag across the page to highlight") }
        findViewById<Button>(R.id.drawBtn).setOnClickListener { setMode(ToolMode.DRAW, "Draw with your finger") }
        findViewById<Button>(R.id.undoBtn).setOnClickListener { if (pdfView.marks.isNotEmpty()) { pdfView.marks.removeAt(pdfView.marks.lastIndex); pdfView.invalidate() } }
        findViewById<Button>(R.id.saveBtn).setOnClickListener { if (sourceUri == null) toast("Open a PDF first") else savePdf.launch("PDFly-edited.pdf") }
        findViewById<Button>(R.id.prevBtn).setOnClickListener { showPage(pageIndex - 1) }
        findViewById<Button>(R.id.nextBtn).setOnClickListener { showPage(pageIndex + 1) }
    }

    private fun loadPdf(uri: Uri) {
        try {
            closePdf(); sourceUri = uri
            pfd = contentResolver.openFileDescriptor(uri, "r") ?: error("Cannot open file")
            renderer = PdfRenderer(pfd!!); pageCount = renderer!!.pageCount; pageIndex = 0
            pdfView.marks.clear(); marksByPage.clear(); emptyHint.visibility = android.view.View.GONE; pdfView.visibility = android.view.View.VISIBLE
            showPage(0)
        } catch (e: Exception) { toast("Could not open PDF: ${e.message}") }
    }

    private fun showPage(index: Int) {
        val r = renderer ?: return
        if (index !in 0 until pageCount) return
        if (renderer != null && pageIndex in 0 until pageCount) marksByPage[pageIndex] = pdfView.marks.toMutableList()
        pageIndex = index
        val page = r.openPage(index)
        val targetWidth = (resources.displayMetrics.widthPixels * 1.8f).toInt().coerceAtLeast(1200)
        val ratio = targetWidth.toFloat() / page.width
        val bmp = Bitmap.createBitmap(targetWidth, (page.height * ratio).toInt(), Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.WHITE); page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); page.close()
        pdfView.pageBitmap = bmp; pdfView.marks.clear(); pdfView.marks.addAll(marksByPage[index] ?: emptyList()); pdfView.mode = ToolMode.VIEW
        pageLabel.text = "${index + 1} / $pageCount"
    }

    private fun setMode(mode: ToolMode, message: String) {
        if (renderer == null) { toast("Open a PDF first"); return }
        pdfView.mode = mode; toast(message)
    }

    private fun addText() {
        if (renderer == null) { toast("Open a PDF first"); return }
        val input = EditText(this).apply { hint = "Text to place on the PDF" }
        AlertDialog.Builder(this).setTitle("Add text").setMessage("After entering the text, tap the page where it should appear.")
            .setView(input).setNegativeButton("Cancel", null).setPositiveButton("Continue") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotEmpty()) { pdfView.mode = ToolMode.TEXT; pdfView.textToPlace = value; toast("Tap the page to place your text") }
            }.show()
    }
    private fun exportPdf(destination: Uri) {
        val inputUri = sourceUri ?: return
        marksByPage[pageIndex] = pdfView.marks.toMutableList()
        try {
            val temp = File(cacheDir, "pdfly-source.pdf")
            contentResolver.openInputStream(inputUri)!!.use { src -> temp.outputStream().use { src.copyTo(it) } }
            PDDocument.load(temp).use { doc ->
                marksByPage.forEach { (idx, pageMarks) ->
                    if (idx !in 0 until doc.numberOfPages) return@forEach
                    val page = doc.getPage(idx)
                    val box = page.mediaBox
                    PDPageContentStream(doc, page, AppendMode.APPEND, true, true).use { stream ->
                    pageMarks.forEach { mark ->
                        val pts = mark.points
                        if (pts.isEmpty()) return@forEach
                        val x = pts[0].x * box.width; val y = box.height - pts[0].y * box.height
                        when (mark.mode) {
                            ToolMode.TEXT -> { stream.beginText(); stream.setFont(PDType1Font.HELVETICA, 12f); stream.setNonStrokingColor(25, 45, 80); stream.newLineAtOffset(x, y); stream.showText(mark.text.take(500)); stream.endText() }
                            ToolMode.HIGHLIGHT -> {
                                stream.setNonStrokingColor(255, 225, 70); val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }; stream.setGraphicsStateParameters(gs)
                                val end = pts.last(); val ex = end.x * box.width; val ey = box.height - end.y * box.height
                                val rx = minOf(x, ex); val ry = minOf(y, ey); val rw = maxOf(2f, kotlin.math.abs(ex - x)); val rh = maxOf(10f, kotlin.math.abs(ey - y))
                                stream.addRect(rx, ry, rw, rh); stream.fill(); stream.setGraphicsStateParameters(PDExtendedGraphicsState())
                            }
                            ToolMode.DRAW -> {
                                stream.setStrokingColor(30, 75, 160); stream.setLineWidth(2f); stream.moveTo(x, y)
                                pts.drop(1).forEach { stream.lineTo(it.x * box.width, box.height - it.y * box.height) }; stream.stroke()
                            }
                            else -> Unit
                        }
                    }
                    }
                }
                contentResolver.openOutputStream(destination, "w")!!.use { doc.save(it) }
            }
            toast("Saved edited copy")
        } catch (e: Exception) { toast("Save failed: ${e.message}") }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    private fun closePdf() { renderer?.close(); renderer = null; pfd?.close(); pfd = null }
    override fun onDestroy() { closePdf(); super.onDestroy() }
}
