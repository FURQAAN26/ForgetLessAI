package com.forgetless.ai.domain.timetable

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import com.forgetless.ai.data.local.entity.TimetableSlotEntity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Extracts timetable text from an uploaded image or PDF using Google ML Kit Text Recognition.
 */
object TimetableOcrProcessor {

    suspend fun extractSlotsFromUri(context: Context, uri: Uri, defaultDayOfWeek: Int = 1): List<TimetableSlotEntity> {
        val rawText = withContext(Dispatchers.IO) {
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            if (mime.contains("pdf") || uri.toString().lowercase().endsWith(".pdf")) {
                recognizePdf(context, uri)
            } else {
                recognizeImageUri(context, uri)
            }
        }
        return TimetableParser.parseOcrText(rawText, defaultDayOfWeek)
    }

    private suspend fun recognizeImageUri(context: Context, uri: Uri): String {
        val image = InputImage.fromFilePath(context, uri)
        return runTextRecognizer(image)
    }

    private suspend fun recognizePdf(context: Context, uri: Uri): String {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return ""
        val sb = StringBuilder()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageLimit = renderer.pageCount.coerceAtMost(3)
                for (i in 0 until pageLimit) {
                    renderer.openPage(i).use { page ->
                        val width = (page.width * 2).coerceIn(400, 2400)
                        val height = (page.height * 2).coerceIn(400, 3200)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val text = runTextRecognizer(InputImage.fromBitmap(bitmap, 0))
                            sb.appendLine(text)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        return sb.toString()
    }

    private suspend fun runTextRecognizer(image: InputImage): String =
        suspendCancellableCoroutine { cont ->
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    recognizer.close()
                    cont.resume(result.text)
                }
                .addOnFailureListener { e ->
                    recognizer.close()
                    cont.resumeWithException(e)
                }
        }
}
