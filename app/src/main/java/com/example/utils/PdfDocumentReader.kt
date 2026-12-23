package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.graphics.createBitmap
import com.example.data.models.SelectedPdfFile
import java.io.File
import java.io.IOException
import java.util.Locale

sealed class PdfValidationResult {
    data object Valid : PdfValidationResult()
    data class Invalid(val reason: String) : PdfValidationResult()
}

/**
 * Zero-permission SAF PDF reader and validator.
 * Validates file type, size, PDF header signature, password encryption, and readability,
 * and cleans up any temporary files immediately after inspection/rendering.
 */
object PdfDocumentReader {

    const val MAX_PDF_BYTES: Long = 15L * 1024L * 1024L // 15 MB (safely below Gemini 20 MB inline payload cap)
    const val MAX_INLINE_PDF_BYTES: Long = 10L * 1024L * 1024L // Render pages to bitmaps if > 10 MB
    const val MAX_RENDERED_PAGES: Int = 10

    private val PDF_MAGIC = "%PDF-".toByteArray(Charsets.US_ASCII)

    /**
     * Pure JVM-testable validation for PDF file metadata and raw header/encryption inspection.
     */
    fun validatePdfMetadataAndHeader(
        fileName: String,
        mimeType: String?,
        bytes: ByteArray
    ): PdfValidationResult {
        val lowerName = fileName.trim().lowercase(Locale.US)
        val lowerMime = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        val isPdfType = lowerMime == "application/pdf" || lowerName.endsWith(".pdf")
        if (!isPdfType) {
            return PdfValidationResult.Invalid("Only PDF files (.pdf) are supported.")
        }
        if (bytes.isEmpty()) {
            return PdfValidationResult.Invalid("The selected PDF file is empty.")
        }
        if (bytes.size.toLong() > MAX_PDF_BYTES) {
            return PdfValidationResult.Invalid(
                "PDF exceeds the 15 MB size limit (${Formatters.formatFileSize(bytes.size.toLong())}). Please upload a smaller or compressed PDF."
            )
        }
        if (!hasValidPdfHeader(bytes)) {
            return PdfValidationResult.Invalid("This file is corrupted or not a valid PDF document.")
        }
        if (looksPasswordProtected(bytes)) {
            return PdfValidationResult.Invalid(
                "This PDF appears to be password-protected. Please unlock or export an unprotected copy and try again."
            )
        }
        return PdfValidationResult.Valid
    }

    fun hasValidPdfHeader(bytes: ByteArray): Boolean {
        if (bytes.size < PDF_MAGIC.size) return false
        // PDF specification permits %PDF- within the first 1024 bytes
        val searchLimit = minOf(bytes.size - PDF_MAGIC.size, 1024)
        for (offset in 0..searchLimit) {
            var matched = true
            for (i in PDF_MAGIC.indices) {
                if (bytes[offset + i] != PDF_MAGIC[i]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    /**
     * Heuristic check for standard PDF /Encrypt dictionary markers in raw bytes (also verified by PdfRenderer).
     */
    fun looksPasswordProtected(bytes: ByteArray): Boolean {
        // Inspect header + trailer windows where /Encrypt appears without scanning huge streams
        val head = String(bytes, 0, minOf(bytes.size, 8192), Charsets.ISO_8859_1)
        val tailStart = (bytes.size - 16384).coerceAtLeast(0)
        val tail = String(bytes, tailStart, bytes.size - tailStart, Charsets.ISO_8859_1)
        val combined = "$head\n$tail"
        return Regex("/Encrypt\\s+(\\d+\\s+\\d+\\s+R|<<)").containsMatchIn(combined)
    }

    /**
     * Reads and validates a user-chosen PDF URI from Android's system document picker.
     * Uses PdfRenderer to confirm the PDF is readable, non-corrupted, and not password-protected.
     */
    fun readAndValidatePdf(context: Context, uri: Uri): Result<SelectedPdfFile> {
        return runCatching {
            val resolver = context.contentResolver
            var displayName = "travel_plan.pdf"
            var reportedSize = -1L

            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: displayName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                }
            }

            if (reportedSize > MAX_PDF_BYTES) {
                throw IllegalArgumentException(
                    "PDF exceeds the 15 MB size limit (${Formatters.formatFileSize(reportedSize)})."
                )
            }

            val mimeType = resolver.getType(uri)
            val bytes = resolver.openInputStream(uri)?.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_PDF_BYTES) {
                        throw IllegalArgumentException("PDF exceeds the 15 MB size limit.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: throw IllegalStateException("Could not open the selected PDF file.")

            val metaCheck = validatePdfMetadataAndHeader(displayName, mimeType, bytes)
            if (metaCheck is PdfValidationResult.Invalid) {
                throw IllegalArgumentException(metaCheck.reason)
            }

            // Verify readability and page count with Android PdfRenderer using an isolated temp file
            // deleted immediately in finally{} to enforce strict temp file retention hygiene.
            val pageCount = inspectPdfPageCount(context, bytes)
            if (pageCount <= 0) {
                throw IllegalArgumentException("This PDF has no readable pages.")
            }

            val safeName = if (displayName.lowercase(Locale.US).endsWith(".pdf")) displayName else "$displayName.pdf"
            SelectedPdfFile(
                uriString = uri.toString(),
                fileName = safeName.take(180),
                sizeBytes = bytes.size.toLong(),
                pageCount = pageCount,
                pdfBytes = bytes
            )
        }
    }

    private fun inspectPdfPageCount(context: Context, pdfBytes: ByteArray): Int {
        val tempFile = File.createTempFile("tp_pdf_check_", ".pdf", context.cacheDir)
        return try {
            tempFile.writeBytes(pdfBytes)
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            }
        } catch (_: SecurityException) {
            throw IllegalArgumentException(
                "This PDF is password-protected. Please remove the password protection and try again."
            )
        } catch (_: IOException) {
            throw IllegalArgumentException(
                "This PDF file appears corrupted or unsupported. Please export a fresh copy and try again."
            )
        } catch (e: Exception) {
            if (e is IllegalArgumentException) throw e
            throw IllegalArgumentException(
                "Unable to read this PDF document (${e.localizedMessage ?: "unreadable format"})."
            )
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    /**
     * Renders a specific range of PDF pages to crisp white-background Bitmaps so large PDFs
     * (> 10 MB) can be processed in memory-safe batches covering EVERY page.
     * Always deletes the temporary file immediately upon completion.
     */
    fun renderPageRangeToBitmaps(
        context: Context,
        pdfBytes: ByteArray,
        startPageIndex: Int,
        pageCount: Int,
        maxDimensionPx: Int = 1280
    ): List<Bitmap> {
        val tempFile = File.createTempFile("tp_pdf_render_", ".pdf", context.cacheDir)
        val bitmaps = mutableListOf<Bitmap>()
        return try {
            tempFile.writeBytes(pdfBytes)
            ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val safeStart = startPageIndex.coerceIn(0, renderer.pageCount)
                    val safeEnd = (safeStart + pageCount.coerceAtLeast(0)).coerceAtMost(renderer.pageCount)
                    for (i in safeStart until safeEnd) {
                        renderer.openPage(i).use { page ->
                            val scale = minOf(
                                maxDimensionPx.toFloat() / page.width.coerceAtLeast(1),
                                maxDimensionPx.toFloat() / page.height.coerceAtLeast(1),
                                2.0f
                            )
                            val w = (page.width * scale).toInt().coerceAtLeast(1)
                            val h = (page.height * scale).toInt().coerceAtLeast(1)
                            val bmp = createBitmap(w, h)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bitmaps.add(bmp)
                        }
                    }
                }
            }
            bitmaps
        } catch (e: Exception) {
            bitmaps.forEach { it.recycle() }
            throw e
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    /**
     * Renders PDF pages to crisp white-background Bitmaps for large PDFs (> 10 MB) or image-heavy scans.
     */
    fun renderPagesToBitmaps(
        context: Context,
        pdfBytes: ByteArray,
        maxPages: Int = MAX_RENDERED_PAGES,
        maxDimensionPx: Int = 1440
    ): List<Bitmap> = renderPageRangeToBitmaps(
        context = context,
        pdfBytes = pdfBytes,
        startPageIndex = 0,
        pageCount = maxPages,
        maxDimensionPx = maxDimensionPx
    )
}
