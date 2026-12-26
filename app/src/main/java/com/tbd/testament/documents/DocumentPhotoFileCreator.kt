package com.tbd.testament.documents

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.tbd.testament.sharedFilesAuthority
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

// Matches the FileProvider's cache path in the manifest
internal const val PHOTOS_FOLDER = "document-photos"

/**
 * Creates the files a camera app saves photos of a document's pages into. The photos of one document stay until
 * [deleteAll] starts the next, so the cache holds at most one document's photos.
 */
class DocumentPhotoFileCreator @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val folder get() = File(context.cacheDir, PHOTOS_FOLDER)

    /** An empty `photo-<time>.jpg` the camera app can write one page to. */
    fun create(): Uri {
        folder.mkdirs()
        val photo = File(folder, "photo-" + SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.ROOT).format(Date()) + ".jpg")
        photo.createNewFile()
        return FileProvider.getUriForFile(context, context.sharedFilesAuthority, photo)
    }

    fun deleteAll() {
        folder.deleteRecursively()
    }
}
