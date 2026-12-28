package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Low-memory bitmap utility tuned for 3GB RAM Android phones.
 * Supports rotation, margin cropping, contrast/sharpness enhancement, and downscaled JPEG encoding.
 */
object ImageProcessor {

    private const val MAX_DIM_PX = 1600
    private const val JPEG_QUALITY = 84

    fun capturesDir(context: Context): File =
        File(context.filesDir, "captures").apply { if (!exists()) mkdirs() }

    suspend fun copyUriToAppStorage(context: Context, uri: Uri, extension: String = "jpg"): File =
        withContext(Dispatchers.IO) {
            val outFile = File(capturesDir(context), "cap_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$extension")
            context.contentResolver.openInputStream(uri)?.use { input ->
                if (extension == "pdf") {
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                } else {
                    val bytes = input.readBytes()
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM_PX, MAX_DIM_PX)
                    val decoded = BitmapFactory.decodeByteArray(
                        bytes,
                        0,
                        bytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    )
                    if (decoded != null) {
                        val scaled = downscaleIfNeeded(decoded, MAX_DIM_PX)
                        FileOutputStream(outFile).use { out ->
                            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                        }
                        if (scaled !== decoded) decoded.recycle()
                        scaled.recycle()
                    } else {
                        FileOutputStream(outFile).use { it.write(bytes) }
                    }
                }
            } ?: throw IllegalStateException("Could not open selected file.")
            outFile
        }

    suspend fun rotateImageFile(path: String, degrees: Float = 90f): Boolean =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext false
            val src = decodeSampled(path, MAX_DIM_PX) ?: return@withContext false
            val matrix = Matrix().apply { postRotate(degrees) }
            val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
            saveBitmap(rotated, file)
            if (rotated !== src) src.recycle()
            rotated.recycle()
            true
        }

    /**
     * Crops away percentage margins from the edges (e.g., 0.08f removes 8% from each border).
     */
    suspend fun cropMargins(path: String, leftPct: Float, topPct: Float, rightPct: Float, bottomPct: Float): Boolean =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext false
            val src = decodeSampled(path, MAX_DIM_PX) ?: return@withContext false
            val x = (src.width * leftPct.coerceIn(0f, 0.35f)).toInt()
            val y = (src.height * topPct.coerceIn(0f, 0.35f)).toInt()
            val w = (src.width * (1f - leftPct.coerceIn(0f, 0.35f) - rightPct.coerceIn(0f, 0.35f))).toInt().coerceAtLeast(100)
            val h = (src.height * (1f - topPct.coerceIn(0f, 0.35f) - bottomPct.coerceIn(0f, 0.35f))).toInt().coerceAtLeast(100)
            val safeW = w.coerceAtMost(src.width - x)
            val safeH = h.coerceAtMost(src.height - y)
            val cropped = Bitmap.createBitmap(src, x, y, safeW, safeH)
            saveBitmap(cropped, file)
            if (cropped !== src) src.recycle()
            cropped.recycle()
            true
        }

    /**
     * Enhances ink contrast and legibility on faint handwritten clinical notes.
     */
    suspend fun enhanceDocumentContrast(path: String, contrast: Float = 1.38f, brightness: Float = -18f): Boolean =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext false
            val src = decodeSampled(path, MAX_DIM_PX) ?: return@withContext false
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val colorMatrix = ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, brightness,
                    0f, contrast, 0f, 0f, brightness,
                    0f, 0f, contrast, 0f, brightness,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            val satMatrix = ColorMatrix().apply { setSaturation(0.25f) }
            colorMatrix.postConcat(satMatrix)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(colorMatrix)
            }
            canvas.drawBitmap(src, 0f, 0f, paint)
            saveBitmap(out, file)
            src.recycle()
            out.recycle()
            true
        }

    suspend fun encodeFileToBase64(path: String, maxDim: Int = 1400): String? =
        withContext(Dispatchers.IO) {
            val file = File(path)
            if (!file.exists()) return@withContext null
            if (path.endsWith(".pdf", ignoreCase = true)) {
                return@withContext Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            }
            val bmp = decodeSampled(path, maxDim) ?: return@withContext null
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
            bmp.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }

    fun decodeSampled(path: String, reqSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, reqSize, reqSize)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun downscaleIfNeeded(bmp: Bitmap, maxDim: Int): Bitmap {
        val largest = maxOf(bmp.width, bmp.height)
        if (largest <= maxDim) return bmp
        val ratio = maxDim.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            bmp,
            (bmp.width * ratio).toInt().coerceAtLeast(1),
            (bmp.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun computeInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun saveBitmap(bmp: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
        }
    }
}
