package digital.tonima.kairos.ui.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import digital.tonima.core.ai.model.AiAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import logcat.LogPriority
import logcat.logcat
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Reads a picked image, shrinks it and re-encodes it as JPEG so it is cheap to send to the model. */
internal object ImageAttachmentLoader {
    private const val MAX_SIDE_PX = 1280
    private const val JPEG_QUALITY = 85
    const val MIME_JPEG = "image/jpeg"

    suspend fun load(
        context: Context,
        uri: Uri,
    ): AiAttachment? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val options =
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight)
                    }
                val bitmap =
                    context.contentResolver.openInputStream(uri)?.use {
                        BitmapFactory.decodeStream(it, null, options)
                    } ?: return@withContext null
                val output = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                bitmap.recycle()
                AiAttachment(MIME_JPEG, output.toByteArray())
            } catch (e: IOException) {
                logcat(LogPriority.WARN) { "Could not read the attached image: ${e.message}" }
                null
            } catch (e: SecurityException) {
                logcat(LogPriority.WARN) { "No permission to read the attached image: ${e.message}" }
                null
            }
        }

    internal fun sampleSizeFor(
        width: Int,
        height: Int,
    ): Int {
        var sample = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= MAX_SIDE_PX) {
            longest /= 2
            sample *= 2
        }
        return sample
    }
}
