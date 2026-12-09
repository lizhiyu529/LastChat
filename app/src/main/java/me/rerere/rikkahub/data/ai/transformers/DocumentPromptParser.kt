package me.rerere.rikkahub.data.ai.transformers

import android.content.Context
import androidx.core.net.toFile
import androidx.core.net.toUri
import java.io.File

internal data class DocumentTextPage(
    val pageNumber: Int,
    val text: String,
)

internal interface DocumentPromptParser {
    fun readText(documentUrl: String): String
}

internal class AndroidDocumentPromptParser(
    private val context: Context,
) : DocumentPromptParser {
    override fun readText(documentUrl: String): String {
        return documentUrl.toFile().readText()
    }

    private fun String.toFile(): File {
        return toUri().toFile()
    }
}
