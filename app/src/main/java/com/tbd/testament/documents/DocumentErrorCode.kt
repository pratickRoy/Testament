package com.tbd.testament.documents

import androidx.annotation.StringRes
import com.tbd.testament.ErrorCode
import com.tbd.testament.R

enum class DocumentErrorCode(
    override val code: String,
    @get:StringRes override val messageResource: Int,
) : ErrorCode {
    /** The picked file is neither a PDF nor an image. */
    UNSUPPORTED_TYPE("DOCUMENT_UNSUPPORTED_TYPE", R.string.error_document_unsupported_type),

    /** The file couldn't be opened, decoded or run through text recognition. */
    UNREADABLE("DOCUMENT_UNREADABLE", R.string.error_document_unreadable),

    /** The PDF needs a password to open. */
    PASSWORD_PROTECTED("DOCUMENT_PASSWORD_PROTECTED", R.string.error_document_password_protected),

    /** The file has more bytes or pages than we read. */
    TOO_LARGE("DOCUMENT_TOO_LARGE", R.string.error_document_too_large),

    /** No text was found anywhere in the document. */
    NO_TEXT("DOCUMENT_NO_TEXT", R.string.error_document_no_text),
}
