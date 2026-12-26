package com.tbd.testament.documents

import android.provider.OpenableColumns
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
        assertTrue(name, name.matches(Regex("""photo-\d{8}-\d{6}-\d{3}\.jpg""")))
    }

    @Test
    fun keepsEachPageUntilDeleteAll() {
        creator.deleteAll()
        val first = creator.create()
        Thread.sleep(5)
        val second = creator.create()

        assertNotEquals(first, second)
        assertEquals(2, File(context.cacheDir, "document-photos").list()!!.size)

        creator.deleteAll()
        assertFalse(File(context.cacheDir, "document-photos").exists())
    }
}
