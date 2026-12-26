package com.tbd.testament.documents

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tbd.testament.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val THUMBNAIL_SAMPLE_SIZE = 16

/** The pages photographed so far, in order, to add to, drop from, or read as one document. */
@Composable
fun DocumentPhotosScreen(
    photoUris: List<Uri>,
    onAddPage: () -> Unit,
    onRemovePage: (Uri) -> Unit,
    onDone: () -> Unit,
    onCancel: () -> Unit,
) {
    BackHandler(onBack = onCancel)
    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text(stringResource(R.string.document_photos_title), style = MaterialTheme.typography.titleLarge)
        Text(pluralStringResource(R.plurals.document_photos_page_count, photoUris.size, photoUris.size), style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(16.dp))
        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(photoUris, key = { _, photoUri -> photoUri.toString() }) { index, photoUri ->
                PageRow(index + 1, photoUri, onRemove = { onRemovePage(photoUri) })
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.document_photos_cancel)) }
            OutlinedButton(onClick = onAddPage) { Text(stringResource(R.string.document_photos_add_page)) }
            Button(onClick = onDone) { Text(stringResource(R.string.document_photos_done)) }
        }
    }
}

@Composable
private fun PageRow(pageNumber: Int, photoUri: Uri, onRemove: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            thumbnailOf(photoUri)?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Text(
            stringResource(R.string.document_photos_page, pageNumber),
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        TextButton(onClick = onRemove) { Text(stringResource(R.string.document_photos_remove)) }
    }
}

/** A small copy of the photo, decoded off the main thread; null until it's ready or if it can't be read. */
@Composable
private fun thumbnailOf(photoUri: Uri): ImageBitmap? {
    val context = LocalContext.current
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, photoUri) {
        value = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(photoUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = THUMBNAIL_SAMPLE_SIZE })
            }?.asImageBitmap()
        }
    }
    return thumbnail
}
