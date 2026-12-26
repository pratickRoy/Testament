package com.tbd.testament

import android.content.Context

/** The FileProvider in the manifest that hands the app's own files to other apps, e.g. the camera or Drive. */
val Context.sharedFilesAuthority: String get() = "$packageName.shared-files"
