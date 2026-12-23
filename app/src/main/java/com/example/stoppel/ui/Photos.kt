package com.example.stoppel.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import com.example.stoppel.data.Cutout
import java.io.File
import kotlin.math.max

object Photos {
    fun load(path: String, maxSize: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSize) sample *= 2
        val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val turn = runCatching {
            when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
        if (turn == 0f) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(turn) }, true)
    }.getOrNull()

    fun copy(context: Context, uri: Uri, target: File): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
    }.isSuccess

    fun saveDevice(context: Context, uri: Uri, target: File): Cutout.Result? {
        val temp = File(context.cacheDir, "device-import")
        try {
            if (!copy(context, uri, temp)) return null
            val loaded = load(temp.path, 1400) ?: return null
            val source = loaded.copy(Bitmap.Config.ARGB_8888, false)
            val w = source.width
            val h = source.height
            val pixels = IntArray(w * h).also { source.getPixels(it, 0, w, 0, 0, w, h) }
            val result = Cutout.run(pixels, w, h)
            val b = result.box
            val out = Bitmap.createBitmap(pixels, b.top * w + b.left, w, b.width, b.height, Bitmap.Config.ARGB_8888)
            target.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return result
        } catch (e: Exception) {
            return null
        } finally {
            temp.delete()
        }
    }
}
