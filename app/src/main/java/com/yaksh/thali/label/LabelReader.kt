package com.yaksh.thali.label

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Text on a photographed nutrition label (chunk 29), as lines with where they sit. Behind an
 * interface like `MealParser`, so no ML Kit type reaches the parser or the UI, and the parser is
 * JVM-tested on recorded readings.
 */
interface LabelReader {
    /** Throws on an unreadable image; an image with no text is an empty list. */
    suspend fun read(image: Uri): List<OcrLine>
}

/** One line of text and its box in image pixels (top-left origin). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerY get() = (top + bottom) / 2
    val height get() = bottom - top
}

/** On-device ML Kit text recognition, the bundled Latin model: offline, no download, nothing sent anywhere. */
class MlKitLabelReader(private val context: Context) : LabelReader {
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun read(image: Uri): List<OcrLine> = withContext(Dispatchers.IO) {
        // fromFilePath applies the photo's EXIF rotation.
        val input = InputImage.fromFilePath(context, image)
        val text = suspendCancellableCoroutine { cont ->
            recognizer.process(input)
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
        text.textBlocks.flatMap { it.lines }.mapNotNull { l ->
            val b = l.boundingBox ?: return@mapNotNull null
            OcrLine(l.text, b.left, b.top, b.right, b.bottom)
        }
    }
}
