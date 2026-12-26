package com.tbd.testament.documents

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfDocument
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import com.tbd.testament.sharedFilesAuthority
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

// The reader renders every PDF page at this long edge for OCR, so more pixels than this would be thrown away
private const val PHOTO_LONG_EDGE_PIXELS = 2400

/**
 * Combines photos of a document's pages into one PDF, a page per photo in order, so a photographed document is one
 * file like an uploaded one: read, saved as a golden test case and shared the same way.
 */
class DocumentPhotoCombiner @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    suspend fun combine(photoUris: List<Uri>): Uri = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        try {
            photoUris.forEachIndexed { index, photoUri -> addPage(pdf, index + 1, uprightPhoto(photoUri)) }
            val file = File(File(context.cacheDir, PHOTOS_FOLDER).apply { mkdirs() },
                "photos-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + ".pdf")
            file.outputStream().use { pdf.writeTo(it) }
            FileProvider.getUriForFile(context, context.sharedFilesAuthority, file)
        } finally {
            pdf.close()
        }
    }

    private fun addPage(pdf: PdfDocument, pageNumber: Int, photo: Bitmap) {
        try {
            // One point per pixel; the reader scales each page to its OCR size anyway
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(photo.width, photo.height, pageNumber).create())
            page.canvas.drawBitmap(photo, 0f, 0f, null)
            pdf.finishPage(page)
        } finally {
            photo.recycle()
        }
    }

    /** The photo no larger than the reader uses, turned the way the camera held it. */
    private fun uprightPhoto(photoUri: Uri): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openPhoto(photoUri).use { BitmapFactory.decodeStream(it, null, bounds) }
        val longEdge = maxOf(bounds.outWidth, bounds.outHeight)
        if (longEdge <= 0) throw IOException("Not a photo")
        var sampleSize = 1
        while (longEdge / (sampleSize * 2) >= PHOTO_LONG_EDGE_PIXELS) sampleSize *= 2
        val decoded = openPhoto(photoUri).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize }) }
            ?: throw IOException("Not a photo")
        val scale = minOf(1f, PHOTO_LONG_EDGE_PIXELS.toFloat() / maxOf(decoded.width, decoded.height))
        val transform = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotationDegrees(photoUri))
        }
        if (transform.isIdentity) return decoded
        return Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, transform, true).also {
            if (it !== decoded) decoded.recycle()
        }
    }

    private fun rotationDegrees(photoUri: Uri): Float = when (
        openPhoto(photoUri).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
    ) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }

    private fun openPhoto(photoUri: Uri) = context.contentResolver.openInputStream(photoUri) ?: throw IOException("Photo unavailable")
}
