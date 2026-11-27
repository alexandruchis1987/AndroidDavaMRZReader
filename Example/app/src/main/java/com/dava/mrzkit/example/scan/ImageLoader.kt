package com.dava.mrzkit.example.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File
import java.io.InputStream
import kotlin.math.max

/**
 * Decodes pictures for scanning: upright (EXIF orientation applied), opaque,
 * and at a size that keeps MRZ text sharp without holding a full-resolution bitmap.
 */
object ImageLoader {
    const val DEFAULT_MAX_SIDE = 3000

    fun decode(file: File, maxSide: Int = DEFAULT_MAX_SIDE): Bitmap? = decode(maxSide) { file.inputStream() }

    fun decode(context: Context, uri: Uri, maxSide: Int = DEFAULT_MAX_SIDE): Bitmap? =
        decode(maxSide) { context.contentResolver.openInputStream(uri) }

    private fun decode(maxSide: Int, open: () -> InputStream?): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) {
            null
        } else {
            // Subsample by powers of two while staying above the target, then scale exactly.
            var sample = 1
            while (longest / (sample * 2) >= maxSide) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = open()?.use { BitmapFactory.decodeStream(it, null, options) }
            val orientation = open()?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
            decoded?.let { normalise(it, orientation, maxSide) }
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun normalise(source: Bitmap, orientation: Int, maxSide: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        }
        val longest = max(source.width, source.height)
        if (longest > maxSide) {
            val scale = maxSide.toFloat() / longest
            matrix.postScale(scale, scale)
        }
        var bitmap = source
        if (!matrix.isIdentity) {
            bitmap = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
            if (bitmap !== source) source.recycle()
        }
        if (bitmap.hasAlpha() || bitmap.config != Bitmap.Config.ARGB_8888) {
            // Transparent areas become white paper, not black.
            val opaque = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            Canvas(opaque).apply {
                drawColor(Color.WHITE)
                drawBitmap(bitmap, 0f, 0f, null)
            }
            bitmap.recycle()
            bitmap = opaque
        }
        return bitmap
    }
}
