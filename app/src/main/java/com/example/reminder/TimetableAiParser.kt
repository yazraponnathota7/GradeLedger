package com.example.reminder

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.data.SimpleJson
import com.example.data.TIMETABLE_DAYS
import com.example.data.TimetablePeriod
import com.example.data.TimetableScheduleHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.math.max
import kotlin.math.roundToInt

private const val TAG = "TimetableAiParser"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_IMAGE_DIMENSION = 1600
private const val MAX_PDF_PAGES = 3

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class TimetableAiParser {

    private val periodSchema = Schema.obj(
        properties = mapOf(
            "subject" to Schema.string(
                description = "Class/subject name, or 'Free' / 'Leisure' / 'Break' if empty or a break."
            ),
            "startTime" to Schema.string(
                description = "Start time in 24-hour HH:mm format (e.g. 09:00, 14:30)."
            ),
            "endTime" to Schema.string(
                description = "End time in 24-hour HH:mm format (e.g. 10:00, 15:30)."
            )
        )
    )

    private val timetableSchema = Schema.obj(
        properties = mapOf(
            "MONDAY" to Schema.array(items = periodSchema, description = "Ordered periods for Monday"),
            "TUESDAY" to Schema.array(items = periodSchema, description = "Ordered periods for Tuesday"),
            "WEDNESDAY" to Schema.array(items = periodSchema, description = "Ordered periods for Wednesday"),
            "THURSDAY" to Schema.array(items = periodSchema, description = "Ordered periods for Thursday"),
            "FRIDAY" to Schema.array(items = periodSchema, description = "Ordered periods for Friday"),
            "SATURDAY" to Schema.array(items = periodSchema, description = "Ordered periods for Saturday")
        )
    )

    private val systemPromptText = """
        Extract the complete weekly class timetable from the provided image(s) into strict JSON grouped by day keys: "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY".
        Rules:
        - Each period object must contain ONLY: "subject" (string), "startTime" (24-hour "HH:mm"), and "endTime" (24-hour "HH:mm").
        - Do NOT include day, room, faculty, or type fields.
        - Convert 12-hour times (like 1:30 PM or 2:00) cleanly to 24-hour HH:mm (13:30, 14:00) based on a typical daytime school/college timetable.
        - Treat blank cells, "-", "Free", "Leisure", "Break", "Lunch", or "Recess" as leisure periods using "Free", "Leisure", or "Break" as the subject.
        - Keep merged multi-hour lab/class blocks as a single period spanning the full startTime to endTime.
        - If a day has no classes visible (e.g., Saturday), return an empty array [] for that day.
        - Order periods chronologically within each day.
    """.trimIndent()

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = timetableSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun parseFromUri(context: Context, uri: Uri): Result<Map<String, List<TimetablePeriod>>> {
        val bitmaps = mutableListOf<Bitmap>()
        return try {
            val loaded = withContext(Dispatchers.IO) {
                loadBitmapsFromUri(context, uri)
            }
            if (loaded.isEmpty()) {
                return Result.failure(
                    IllegalArgumentException("Could not read image or PDF pages from the selected file.")
                )
            }
            bitmaps.addAll(loaded)

            val promptContent = content {
                bitmaps.forEach { bmp -> image(bmp) }
                text(systemPromptText)
            }

            val jsonText = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty timetable response."))
            }

            val parsed = parseTimetableJson(jsonText)
            if (!TimetableScheduleHelper.hasAnyPeriods(parsed)) {
                return Result.failure(
                    IllegalStateException("No class periods were detected. Try a clearer image or PDF.")
                )
            }
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Timetable parsing timed out after fallback attempt", e)
            Result.failure(Exception("Timetable parsing timed out. Please try again with a clearer image."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse timetable via Firebase AI Logic", e)
            Result.failure(e)
        } finally {
            bitmaps.forEach { bmp ->
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun loadBitmapsFromUri(context: Context, uri: Uri): List<Bitmap> {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri).orEmpty().lowercase()
        val isPdf = mime == "application/pdf" || uri.toString().lowercase().endsWith(".pdf")

        return if (isPdf) {
            renderPdfToBitmaps(context, uri)
        } else {
            decodeScaledImage(context, uri)?.let { listOf(it) } ?: emptyList()
        }
    }

    private fun renderPdfToBitmaps(context: Context, uri: Uri): List<Bitmap> {
        val pfd: ParcelFileDescriptor = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return emptyList()
        val result = mutableListOf<Bitmap>()
        pfd.use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                val pageCount = renderer.pageCount.coerceAtMost(MAX_PDF_PAGES)
                for (index in 0 until pageCount) {
                    renderer.openPage(index).use { page ->
                        val maxSide = max(page.width, page.height).coerceAtLeast(1)
                        val scale = (MAX_IMAGE_DIMENSION.toFloat() / maxSide.toFloat()).coerceIn(1.0f, 3.0f)
                        val targetW = (page.width * scale).roundToInt().coerceIn(1, MAX_IMAGE_DIMENSION)
                        val targetH = (page.height * scale).roundToInt().coerceIn(1, MAX_IMAGE_DIMENSION)
                        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        result.add(bitmap)
                    }
                }
            }
        }
        return result
    }

    private fun decodeScaledImage(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > MAX_IMAGE_DIMENSION * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input, null, decodeOpts)
        } ?: return null

        val maxSide = max(decoded.width, decoded.height)
        if (maxSide <= MAX_IMAGE_DIMENSION) return decoded

        val ratio = MAX_IMAGE_DIMENSION.toFloat() / maxSide.toFloat()
        val newW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
        val newH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(decoded, newW, newH, true)
        if (scaled != decoded && !decoded.isRecycled) {
            decoded.recycle()
        }
        return scaled
    }

    companion object {
        internal fun parseTimetableJson(jsonString: String): Map<String, List<TimetablePeriod>> {
            val root = SimpleJson.parse(jsonString) as? Map<*, *>
                ?: throw IllegalArgumentException("Invalid timetable JSON object.")
            val result = linkedMapOf<String, List<TimetablePeriod>>()
            TIMETABLE_DAYS.forEach { day ->
                val arr = root[day] as? List<*> ?: emptyList<Any?>()
                val periods = mutableListOf<TimetablePeriod>()
                arr.forEach { item ->
                    val obj = item as? Map<*, *> ?: return@forEach
                    val subject = (obj["subject"] as? String).orEmpty().trim().ifEmpty { "Free" }
                    val startTime = TimetableScheduleHelper.normalizeTime(
                        (obj["startTime"] as? String).orEmpty()
                    ) ?: return@forEach
                    val endTime = TimetableScheduleHelper.normalizeTime(
                        (obj["endTime"] as? String).orEmpty()
                    ) ?: return@forEach
                    periods.add(
                        TimetablePeriod(
                            subject = subject,
                            startTime = startTime,
                            endTime = endTime,
                            customReminderMinutes = null
                        )
                    )
                }
                result[day] = TimetableScheduleHelper.sortedPeriods(periods)
            }
            return result
        }
    }
}
