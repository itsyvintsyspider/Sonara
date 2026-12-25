package io.github.itsyvintsyspider.sonara.ui

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

suspend fun Context.write(uri: Uri, text: String) = withContext(Dispatchers.IO) {
    runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
}

/** Null when the file cannot be read or is larger than [limit]. */
suspend fun Context.readBytes(uri: Uri, limit: Int): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        contentResolver.openInputStream(uri)!!.use { it.readNBytes(limit + 1) }.takeIf { it.size <= limit }
    }.getOrNull()
}
