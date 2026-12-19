package com.tbd.testament.documents.recognition

import com.tbd.testament.documents.Document
import com.tbd.testament.documents.DocumentBounds
import com.tbd.testament.documents.DocumentLine
import com.tbd.testament.documents.DocumentPage

/** A one-page document with each line on its own row, as OCR would read it. */
fun documentOfLines(vararg lines: String) = Document(
    name = "test.pdf",
    pages = listOf(
        DocumentPage(800, 1200, lines.mapIndexed { index, line ->
            DocumentLine(line, DocumentBounds(left = 0, top = index * 30, right = 800, bottom = index * 30 + 20))
        })
    )
)
