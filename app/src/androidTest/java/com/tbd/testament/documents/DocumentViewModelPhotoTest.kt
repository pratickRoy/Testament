package com.tbd.testament.documents

import androidx.test.platform.app.InstrumentationRegistry
import com.tbd.testament.documents.recognition.TestamentDocumentRecognizer
import org.junit.Assert.assertEquals
import org.junit.Test

/** The photo steps only; reading the combined PDF is the same as reading an upload. */
class DocumentViewModelPhotoTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val viewModel = DocumentViewModel(
        DocumentReader(context), TestamentDocumentRecognizer(emptyList()), DocumentPhotoFileCreator(context), DocumentPhotoCombiner(context),
    )

    private val step get() = viewModel.state.value.step

    private fun takePhoto(taken: Boolean = true) = viewModel.newPhotoUri().also { viewModel.photoTaken(taken) }

    @Test
    fun collectsEachPageInOrder() {
        val first = takePhoto()
        Thread.sleep(5)
        val second = takePhoto()

        assertEquals(DocumentStep.TakingPhotos(listOf(first, second)), step)
    }

    @Test
    fun aCancelledPhotoAddsNoPage() {
        val first = takePhoto()
        takePhoto(taken = false)

        assertEquals(DocumentStep.TakingPhotos(listOf(first)), step)
    }

    @Test
    fun removingThePagesOneByOneEndsBackAtChoosing() {
        val first = takePhoto()
        Thread.sleep(5)
        val second = takePhoto()

        viewModel.removePhoto(first)
        assertEquals(DocumentStep.TakingPhotos(listOf(second)), step)
        viewModel.removePhoto(second)
        assertEquals(DocumentStep.ChooseDocument, step)
    }

    @Test
    fun cancellingDropsThePages() {
        takePhoto()
        viewModel.cancelPhotos()

        assertEquals(DocumentStep.ChooseDocument, step)
    }
}
