package com.tbd.testament.documents

import android.net.Uri
import com.tbd.testament.documents.recognition.TestamentDocumentCandidate

/** What reading a document found, kept so a debug build can save it as a golden test case. */
data class DocumentRecognition(val documentUri: Uri, val candidates: List<TestamentDocumentCandidate>)
