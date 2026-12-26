package com.tbd.testament.documents

import android.provider.OpenableColumns
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DocumentPhotoFileCreatorTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val creator = DocumentPhotoFileCreator(context)

    @Test
    fun createsAWritableJpegTheReaderTreatsAsAnImage() {
        val photoUri = creator.create()

        context.contentResolver.openOutputStream(photoUri)!!.use { it.write(byteArrayOf(1, 2, 3)) }

        assertEquals("image/jpeg", context.contentResolver.getType(photoUri))
        val name = context.contentResolver.query(photoUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)!!.use { it.moveToFirst(); it.getString(0) }
        assertTrue(name, name.matches(Regex("""photo-\d{8}-\d{6}\.jpg""")))
    }

    @Test
    fun keepsOnlyTheNewestPhoto() {
        creator.create()
        File(context.cacheDir, "document-photos/photo-from-before.jpg").writeText("old")

        creator.create()

        assertEquals(1, File(context.cacheDir, "document-photos").list()!!.size)
    }
}
