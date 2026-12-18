package com.tbd.testament.documents

import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentTextTest {

    @Test
    fun putsTableCellsReadColumnByColumnBackIntoRows() {
        // OCR order: the whole Date column, then the whole Amount column
        val page = DocumentPage(
            width = 1000,
            height = 1000,
            lines = listOf(
                DocumentLine("Date", DocumentBounds(left = 10, top = 100, right = 100, bottom = 120)),
                DocumentLine("05-03-2026", DocumentBounds(left = 10, top = 130, right = 150, bottom = 150)),
                DocumentLine("Amount", DocumentBounds(left = 400, top = 101, right = 500, bottom = 121)),
                DocumentLine("1,200.00", DocumentBounds(left = 400, top = 129, right = 520, bottom = 149)),
            )
        )

        assertEquals("Date Amount\n05-03-2026 1,200.00", page.text)
    }

    @Test
    fun keepsLinesFurtherApartThanHalfALineOnSeparateRows() {
        val page = DocumentPage(
            width = 1000,
            height = 1000,
            lines = listOf(
                DocumentLine("Closing Balance:", DocumentBounds(left = 10, top = 100, right = 200, bottom = 120)),
                DocumentLine("13,000.00", DocumentBounds(left = 10, top = 115, right = 150, bottom = 135)),
            )
        )

        assertEquals("Closing Balance:\n13,000.00", page.text)
    }

    @Test
    fun separatesPagesWithABlankLine() {
        val documentText = DocumentText(
            documentName = "statement.pdf",
            pages = listOf(
                DocumentPage(100, 100, listOf(DocumentLine("Page one", DocumentBounds(0, 0, 50, 10)))),
                DocumentPage(100, 100, listOf(DocumentLine("Page two", DocumentBounds(0, 0, 50, 10)))),
            )
        )

        assertEquals("Page one\n\nPage two", documentText.text)
    }
}
