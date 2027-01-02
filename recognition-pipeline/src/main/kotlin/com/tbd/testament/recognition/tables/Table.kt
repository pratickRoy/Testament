package com.tbd.testament.recognition.tables

/**
 * A column table: a row of headers with rows of values under them, e.g. a statement's balance summary or its list of
 * transactions. Built from the OCR lines by the IdentifyTables steps, so rules read cells, not positions.
 *
 * @property pages the pages the table is printed on, more than one when it continues onto the next page
 * @property rows one entry per row, each with one cell per header, null where the row has no value for it
 * @property repeatedOnPages every page the same table is printed on, e.g. a summary repeated at the top of each page;
 * empty when it's printed once
 */
internal data class Table(
    val pages: List<Int>,
    val headers: List<String>,
    val rows: List<List<String?>>,
    val repeatedOnPages: List<Int>,
)
