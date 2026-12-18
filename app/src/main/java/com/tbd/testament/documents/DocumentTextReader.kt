package com.tbd.testament.documents

import android.content.Context
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.core.graphics.createBitmap
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tbd.testament.BadRequestException
import com.tbd.testament.NonRetryableException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt

private const val PDF_MIME_TYPE = "application/pdf"
private const val MAXIMUM_PDF_BYTES = 50 * 1024 * 1024
private const val MAXIMUM_PDF_PAGES = 50
private const val OCR_LONG_EDGE_PIXELS = 2400

/**
 * Reads a PDF or image into lines of text with their positions, using on-device ML Kit OCR.
 *
 * PDFs are rendered and OCR'd too, rather than using their embedded text: Android's embedded text API
 * doesn't give reliable per-line positions, and OCR gives every document the same layout information.
 */
class DocumentTextReader @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    suspend fun read(documentUri: Uri): DocumentText = withContext(Dispatchers.IO) {
        val mimeType = context.contentResolver.getType(documentUri)
        val pages = try {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS).use { recognizer ->
                when {
                    mimeType == PDF_MIME_TYPE -> readPdf(documentUri, recognizer)
                    mimeType?.startsWith("image/") == true ->
                        listOf(recognize(InputImage.fromFilePath(context, documentUri), recognizer))
                    else -> throw BadRequestException(DocumentErrorCode.UNSUPPORTED_TYPE)
                }
            }
        } catch (exception: IOException) {
            throw NonRetryableException(DocumentErrorCode.UNREADABLE, exception)
        } catch (exception: MlKitException) {
            throw NonRetryableException(DocumentErrorCode.UNREADABLE, exception)
        } catch (exception: SecurityException) {
            // The picker's read grant is gone, e.g. after the app was restored from the background
            throw NonRetryableException(DocumentErrorCode.UNREADABLE, exception)
        }
        if (pages.all { it.lines.isEmpty() }) throw BadRequestException(DocumentErrorCode.NO_TEXT)
        DocumentText(displayName(documentUri), pages)
    }

    private suspend fun readPdf(documentUri: Uri, recognizer: TextRecognizer): List<DocumentPage> {
        // Document providers can supply streams, while PdfRenderer needs a seekable descriptor
        val temporaryPdf = File.createTempFile("document-", ".pdf", context.cacheDir)
        try {
            copyPdf(documentUri, temporaryPdf)
            return openRenderer(temporaryPdf).use { renderer ->
                if (renderer.pageCount > MAXIMUM_PDF_PAGES) throw BadRequestException(DocumentErrorCode.TOO_LARGE)
                (0 until renderer.pageCount).map { pageIndex ->
                    currentCoroutineContext().ensureActive()
                    renderer.openPage(pageIndex).use { page -> readPage(page, recognizer) }
                }
            }
        } finally {
            temporaryPdf.delete()
        }
    }

    private suspend fun copyPdf(documentUri: Uri, temporaryPdf: File) {
        val input = context.contentResolver.openInputStream(documentUri) ?: throw IOException("PDF stream unavailable")
        input.use { source ->
            temporaryPdf.outputStream().use { destination ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var totalBytes = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val bytesRead = source.read(buffer)
                    if (bytesRead == -1) break
                    totalBytes += bytesRead
                    if (totalBytes > MAXIMUM_PDF_BYTES) throw BadRequestException(DocumentErrorCode.TOO_LARGE)
                    destination.write(buffer, 0, bytesRead)
                }
            }
        }
    }

    private fun openRenderer(temporaryPdf: File): PdfRenderer {
        val descriptor = ParcelFileDescriptor.open(temporaryPdf, ParcelFileDescriptor.MODE_READ_ONLY)
        try {
            return PdfRenderer(descriptor)
        } catch (exception: SecurityException) {
            descriptor.close()
            throw BadRequestException(DocumentErrorCode.PASSWORD_PROTECTED, exception)
        } catch (exception: IOException) {
            descriptor.close()
            throw exception
        }
    }

    private suspend fun readPage(page: PdfRenderer.Page, recognizer: TextRecognizer): DocumentPage {
        val scale = OCR_LONG_EDGE_PIXELS.toDouble() / maxOf(page.width, page.height).coerceAtLeast(1)
        val image = createBitmap(
            (page.width * scale).roundToInt().coerceAtLeast(1),
            (page.height * scale).roundToInt().coerceAtLeast(1),
        )
        try {
            // Pages are drawn without a background, so start from white paper
            image.eraseColor(Color.WHITE)
            page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return recognize(InputImage.fromBitmap(image, 0), recognizer)
        } finally {
            image.recycle()
        }
    }

    private suspend fun recognize(image: InputImage, recognizer: TextRecognizer): DocumentPage {
        currentCoroutineContext().ensureActive()
        // ML Kit may still read the bitmap after cancellation, so let it finish before the caller recycles it
        val recognizedText = withContext(NonCancellable) { recognizer.process(image).await() }
        val lines = recognizedText.textBlocks.flatMap { block -> block.lines }.mapNotNull { line ->
            val box = line.boundingBox ?: return@mapNotNull null
            DocumentLine(line.text, DocumentBounds(box.left, box.top, box.right, box.bottom))
        }
        return DocumentPage(image.width, image.height, lines)
    }

    /** Falls back to the URI's last path segment when the provider doesn't report a display name. */
    private fun displayName(documentUri: Uri): String {
        val queriedName = runCatching {
            context.contentResolver.query(documentUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        return queriedName ?: documentUri.lastPathSegment ?: documentUri.toString()
    }
}
