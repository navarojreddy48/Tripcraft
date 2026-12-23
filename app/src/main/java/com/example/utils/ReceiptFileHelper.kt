package com.example.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.data.models.ReceiptAttachmentDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale

object ReceiptFileHelper {

    const val MAX_UPLOAD_BYTES: Long = 5L * 1024L * 1024L // 5 MB source limit
    private const val MAX_FIRESTORE_BASE64_CHARS: Int = 850_000
    private const val MAX_RECEIPT_DIMENSION_PX: Int = 1280

    val ALLOWED_MIME_TYPES: Set<String> = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "application/pdf"
    )

    fun validateFileMetadata(fileName: String, mimeType: String?, sizeBytes: Long): String? {
        val normalizedMime = normalizeMimeType(fileName, mimeType)
        if (normalizedMime !in ALLOWED_MIME_TYPES) {
            return "Unsupported file type. Please choose a JPG, PNG, or PDF receipt."
        }
        if (sizeBytes <= 0L) {
            return "Selected file is empty."
        }
        if (sizeBytes > MAX_UPLOAD_BYTES) {
            return "Receipt file is too large (max 5 MB)."
        }
        return null
    }

    fun normalizeMimeType(fileName: String, mimeType: String?): String {
        val cleaned = mimeType?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleaned in ALLOWED_MIME_TYPES) return if (cleaned == "image/jpg") "image/jpeg" else cleaned
        val lowerName = fileName.lowercase(Locale.US)
        return when {
            lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg") -> "image/jpeg"
            lowerName.endsWith(".png") -> "image/png"
            lowerName.endsWith(".pdf") -> "application/pdf"
            else -> cleaned
        }
    }

    /**
     * Reads, EXIF-rotates, and compresses a receipt on Dispatchers.IO so UI stays responsive.
     */
    suspend fun readReceiptFromUriAsync(context: Context, uri: Uri): Result<ReceiptAttachmentDraft> {
        val appContext = context.applicationContext
        return withContext(Dispatchers.IO) {
            readReceiptFromUri(appContext, uri)
        }
    }

    /**
     * Reads a receipt URI chosen via Android Photo Picker or System Document Picker (zero storage permissions).
     * Images are EXIF-rotated and resized/compressed neatly so they fit comfortably in Firestore receipt storage.
     */
    fun readReceiptFromUri(context: Context, uri: Uri): Result<ReceiptAttachmentDraft> {
        return runCatching {
            val resolver = context.contentResolver
            var displayName = "receipt"
            var reportedSize = -1L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                }
            }

            val rawMime = resolver.getType(uri)
            val mimeType = normalizeMimeType(displayName, rawMime)
            if (reportedSize > MAX_UPLOAD_BYTES) {
                throw IllegalArgumentException("Receipt exceeds 5 MB limit.")
            }

            val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Could not read selected receipt file.")

            val validationError = validateFileMetadata(displayName, mimeType, rawBytes.size.toLong())
            if (validationError != null) {
                throw IllegalArgumentException(validationError)
            }

            val finalBytes: ByteArray
            val finalMime: String
            if (mimeType == "application/pdf") {
                val base64LenEstimate = ((rawBytes.size + 2) / 3) * 4
                if (base64LenEstimate > MAX_FIRESTORE_BASE64_CHARS) {
                    throw IllegalArgumentException("PDF receipt must be under 600 KB for cloud sync. Please upload a smaller PDF or a photo of the bill.")
                }
                finalBytes = rawBytes
                finalMime = "application/pdf"
            } else {
                finalBytes = compressImageForCloud(rawBytes)
                finalMime = "image/jpeg"
            }

            val encoded = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
            if (encoded.length > MAX_FIRESTORE_BASE64_CHARS) {
                throw IllegalArgumentException("Compressed receipt still exceeds storage limit. Please try a smaller image.")
            }

            val safeName = if (displayName.contains('.')) displayName else when (finalMime) {
                "application/pdf" -> "$displayName.pdf"
                else -> "$displayName.jpg"
            }

            ReceiptAttachmentDraft(
                fileName = safeName.take(180),
                mimeType = finalMime,
                sizeBytes = finalBytes.size.toLong(),
                dataBase64 = encoded
            )
        }
    }

    private fun compressImageForCloud(rawBytes: ByteArray): ByteArray {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        val sampleSize = computeInSampleSize(
            width = boundsOpts.outWidth,
            height = boundsOpts.outHeight,
            reqSize = MAX_RECEIPT_DIMENSION_PX
        )
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: throw IllegalArgumentException("Could not decode image receipt.")

        val oriented = applyExifOrientation(rawBytes, decoded)
        if (oriented !== decoded) decoded.recycle()

        val scale = minOf(
            MAX_RECEIPT_DIMENSION_PX.toFloat() / oriented.width.coerceAtLeast(1),
            MAX_RECEIPT_DIMENSION_PX.toFloat() / oriented.height.coerceAtLeast(1),
            1f
        )
        val resized = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                oriented,
                (oriented.width * scale).toInt().coerceAtLeast(1),
                (oriented.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            oriented
        }
        var quality = 82
        var output: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            output = stream.toByteArray()
            quality -= 12
        } while (((output.size + 2) / 3) * 4 > MAX_FIRESTORE_BASE64_CHARS && quality >= 30)

        if (resized !== oriented) resized.recycle()
        oriented.recycle()
        return output
    }

    private fun computeInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        if (height > reqSize || width > reqSize) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqSize && (halfW / inSampleSize) >= reqSize) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifOrientation(rawBytes: ByteArray, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(ByteArrayInputStream(rawBytes))
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = exifOrientationMatrix(orientation) ?: return bitmap
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    internal fun exifOrientationMatrix(orientation: Int): Matrix? {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            else -> return null
        }
        return matrix
    }

    fun decodeReceiptBitmap(dataBase64: String): Bitmap? {
        return runCatching {
            val bytes = Base64.decode(dataBase64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
}
