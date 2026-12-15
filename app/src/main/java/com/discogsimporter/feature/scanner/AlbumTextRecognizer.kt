package com.discogsimporter.feature.scanner

import com.discogsimporter.domain.model.TextSearchDraft
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.Closeable

/** Bundled Latin model; camera frames are never persisted or uploaded by app code. */
class AlbumTextRecognizer : Closeable {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    fun recognize(image: InputImage): Task<List<String>> = recognizer.process(image).continueWith { task ->
        if (!task.isSuccessful) throw task.exception ?: IllegalStateException("Text recognition failed")
        TextSearchDraft.fromLines(task.result.textBlocks.flatMap { block -> block.lines.map { it.text } }).lines
    }

    override fun close() = recognizer.close()
}
