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
private const val PHOTOS_FOLDER = "document-photos"

/**
 * Creates the file a camera app saves a photo of a document into, replacing the previous photo so the cache holds
 * at most one. The photo is then read like any picked image.
 */
class DocumentPhotoFileCreator @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** An empty `photo-<time>.jpg` the camera app can write to. */
    fun create(): Uri {
        val folder = File(context.cacheDir, PHOTOS_FOLDER).apply { deleteRecursively(); mkdirs() }
        val photo = File(folder, "photo-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) + ".jpg")
        photo.createNewFile()
        return FileProvider.getUriForFile(context, context.sharedFilesAuthority, photo)
    }
}
