package com.example.saveshealthdata.core.files

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class DocumentWriter(private val resolver: ContentResolver) {
    suspend fun write(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        val stream = resolver.openOutputStream(uri, "wt")
            ?: error("Не удалось открыть выбранный файл")
        stream.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
    }
}
