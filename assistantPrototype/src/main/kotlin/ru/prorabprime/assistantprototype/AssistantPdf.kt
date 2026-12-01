package ru.prorabprime.assistantprototype

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import java.io.File

internal fun renderAssistantPdf(context: Context, uri: Uri): File {
    val source = File.createTempFile("assistant-source-", ".pdf", context.cacheDir)
    try {
        copyPdf(context, uri, source)
        return android.os.ParcelFileDescriptor.open(source, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd.dup()).use { renderer ->
                check(renderer.pageCount in 1..MAX_PDF_PAGES) { "Выберите PDF с чеком из 1–4 страниц." }
                renderPages(renderer, context.cacheDir)
            }
        }
    } finally {
        source.delete()
    }
}

private fun copyPdf(
    context: Context,
    uri: Uri,
    source: File,
) {
    context.contentResolver.openInputStream(uri)?.use { input ->
        source.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var bytes = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                bytes += count
                check(bytes <= MAX_PDF_BYTES) { "Размер PDF должен быть не больше 15 МБ." }
                output.write(buffer, 0, count)
            }
        }
    } ?: error("Не удалось открыть PDF.")
}

private fun renderPages(renderer: PdfRenderer, directory: File): File {
    val tileHeight = MAX_PDF_HEIGHT / renderer.pageCount
    val dimensions = List(renderer.pageCount) { index ->
        renderer.openPage(index).use { page ->
            val scale = minOf(PDF_WIDTH.toFloat() / page.width, tileHeight.toFloat() / page.height)
            (page.width * scale).toInt().coerceAtLeast(1) to (page.height * scale).toInt().coerceAtLeast(1)
        }
    }
    val sheet = Bitmap.createBitmap(
        dimensions.maxOf { it.first },
        dimensions.sumOf { it.second },
        Bitmap.Config.ARGB_8888,
    )
    val canvas = Canvas(sheet)
    sheet.eraseColor(Color.WHITE)
    try {
        var top = 0f
        dimensions.forEachIndexed { index, (width, height) ->
            renderer.openPage(index).use { page ->
                val tile = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                try {
                    tile.eraseColor(Color.WHITE)
                    val scale = Matrix().apply {
                        setScale(width.toFloat() / page.width, height.toFloat() / page.height)
                    }
                    page.render(tile, null, scale, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    canvas.drawBitmap(tile, 0f, top, null)
                    top += height
                } finally {
                    tile.recycle()
                }
            }
        }
        val output = File.createTempFile("assistant-receipt-", ".jpg", directory)
        output.outputStream().use { check(sheet.compress(Bitmap.CompressFormat.JPEG, PDF_JPEG_QUALITY, it)) }
        return output
    } finally {
        sheet.recycle()
    }
}

private const val PDF_WIDTH = 1_280
private const val MAX_PDF_HEIGHT = 4_096
private const val MAX_PDF_PAGES = 4
private const val MAX_PDF_BYTES = 15_000_000L
private const val PDF_JPEG_QUALITY = 92
