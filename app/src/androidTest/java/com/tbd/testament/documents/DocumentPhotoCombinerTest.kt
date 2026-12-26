package com.tbd.testament.documents

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class DocumentPhotoCombinerTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val photoFileCreator = DocumentPhotoFileCreator(context)
    private val combiner = DocumentPhotoCombiner(context)

    /** A photo of [width] by [height] pixels, saved by a camera that was turned [exifOrientation]. */
    private fun photo(width: Int, height: Int, exifOrientation: Int = ExifInterface.ORIENTATION_NORMAL): Uri {
        Thread.sleep(5)
        val photoUri = photoFileCreator.create()
        val image = createBitmap(width, height).apply { eraseColor(Color.WHITE) }
        context.contentResolver.openOutputStream(photoUri)!!.use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        image.recycle()
        val file = File(File(context.cacheDir, "document-photos"), photoUri.lastPathSegment!!)
        ExifInterface(file.path).apply { setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation.toString()); saveAttributes() }
        return photoUri
    }

    /** Each page's width and height, in order. */
    private fun pageSizesOf(pdfUri: Uri): List<Pair<Int, Int>> =
        context.contentResolver.openFileDescriptor(pdfUri, "r")!!.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                (0 until renderer.pageCount).map { index -> renderer.openPage(index).use { it.width to it.height } }
            }
        }

    @Test
    fun makesOnePdfPagePerPhotoInOrder() {
        photoFileCreator.deleteAll()
        val pdfUri = runBlocking { combiner.combine(listOf(photo(300, 200), photo(200, 300))) }

        assertEquals("application/pdf", context.contentResolver.getType(pdfUri))
        assertEquals(listOf(300 to 200, 200 to 300), pageSizesOf(pdfUri))
    }

    @Test
    fun turnsEachPhotoTheWayTheCameraWasHeld() {
        photoFileCreator.deleteAll()
        val pdfUri = runBlocking { combiner.combine(listOf(photo(300, 200, ExifInterface.ORIENTATION_ROTATE_90))) }

        assertEquals(listOf(200 to 300), pageSizesOf(pdfUri))
    }

    @Test
    fun shrinksPhotosToTheSizeTheReaderUses() {
        photoFileCreator.deleteAll()
        val pdfUri = runBlocking { combiner.combine(listOf(photo(4800, 3600))) }

        assertEquals(listOf(2400 to 1800), pageSizesOf(pdfUri))
    }
}
